package com.mashrafe.socialtracker;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort PUBLIC follower counts — no login, no API key.
 *
 * Reliable:  Telegram public channel/group page (t.me/s/<name>),
 *            YouTube public channel page (subscriberCountText).
 * Attempted: TikTok / Instagram / Facebook / X public pages. Those
 *            platforms usually demand login or an official API, so a
 *            parse failure is normal and honest: the caller keeps the
 *            last known count and the user can enter it manually.
 *
 * Abbreviated counts on public pages (12.3K, 1.23M) are approximate;
 * Result.approx flags that so the UI can say so and never overwrite
 * an exact manual entry with a rounded number.
 */
public class Fetcher {
    public static class Result{
        public boolean ok; public long count=-1; public boolean approx;
        public String source="",error="";
    }
    public interface Progress{ void onOne(String name,Result r); }

    /** Platforms where public fetch is realistically expected to work. */
    public static boolean reliable(String platform){
        return "Telegram".equals(platform)||"YouTube".equals(platform);
    }
    public static boolean attemptable(String platform){
        return !"Other".equals(platform);
    }

    // ---------- link autofill (v1.1) ----------
    /** What a pasted channel/profile link tells us on its own. */
    public static class LinkInfo{
        public boolean isLink;
        public String platform="Other", username="", nameGuess="", url="";
    }

    private static String[] segments(String path){
        List<String> out=new ArrayList<>();
        if(path!=null) for(String s:path.split("/")){
            if(s.isEmpty()) continue;
            try{ s=java.net.URLDecoder.decode(s,"UTF-8"); }
            catch(Exception ignored){}
            out.add(s);
        }
        return out.toArray(new String[0]);
    }
    private static boolean reserved(String s,String... words){
        String l=s.toLowerCase(Locale.US);
        for(String w:words) if(w.equals(l)) return true;
        return false;
    }
    /** "my_channel.name" -> "My Channel Name"; ids/numbers -> "". */
    public static String prettyName(String username){
        if(username==null) return "";
        String u=username.trim();
        if(u.startsWith("@")) u=u.substring(1);
        if(u.contains("/")) u=u.substring(u.lastIndexOf('/')+1);
        if(u.startsWith("UC")&&u.length()>=20) return "";
        if(u.matches("\\d+")) return "";
        u=u.replaceAll("[._\\-]+"," ")
           .replaceAll("(?<=[a-z])(?=[A-Z])"," ")
           .replaceAll("\\s+"," ").trim();
        if(u.isEmpty()) return "";
        StringBuilder sb=new StringBuilder();
        for(String w:u.split(" ")){
            if(sb.length()>0) sb.append(' ');
            if(w.length()>1&&w.equals(w.toLowerCase(Locale.US)))
                sb.append(Character.toUpperCase(w.charAt(0)))
                  .append(w.substring(1));
            else sb.append(w);
        }
        return sb.toString();
    }

    /**
     * Parse a pasted link (or a bare @handle) into platform +
     * username + a name guess. No network here; fetchPublicName()
     * refines the name from the public page title afterwards.
     */
    public static LinkInfo parseLink(String raw){
        LinkInfo li=new LinkInfo();
        if(raw==null) return li;
        String s=raw.trim();
        if(s.isEmpty()) return li;
        // pasted share text: keep the first URL-looking token
        if(s.contains(" ")||s.contains("\n")){
            for(String tok:s.split("\\s+")){
                String lt=tok.toLowerCase(Locale.US);
                if(lt.contains("://")||lt.startsWith("www.")
                        ||lt.contains(".com/")||lt.contains("t.me/")){
                    s=tok; break;
                }
            }
        }
        String low=s.toLowerCase(Locale.US);
        boolean looksLink=low.contains("://")||low.startsWith("www.")
            ||low.matches("^(t\\.me|telegram\\.me|x\\.com|twitter\\.com|"
                +"youtube\\.com|youtu\\.be|facebook\\.com|fb\\.com|"
                +"instagram\\.com|tiktok\\.com)/.*")
            ||low.matches("^[a-z0-9-]+(\\.[a-z0-9-]+)+/.*");
        if(!looksLink){
            li.username=s.startsWith("@")?s.substring(1):s;
            li.nameGuess=prettyName(li.username);
            return li;
        }
        String url=s;
        if(!low.contains("://")) url="https://"+s;
        li.isLink=true; li.url=url;
        java.net.URI uri;
        try{ uri=new java.net.URI(url); }
        catch(Exception e){ li.username=url; return li; }
        String host=uri.getHost()==null?"":uri.getHost()
            .toLowerCase(Locale.US);
        if(host.startsWith("www.")) host=host.substring(4);
        if(host.startsWith("m.")) host=host.substring(2);
        if(host.startsWith("mobile.")) host=host.substring(7);
        String[] seg=segments(uri.getPath());
        String query=uri.getRawQuery()==null?"":uri.getRawQuery();
        switch(host){
            case "t.me": case "telegram.me": case "telegram.org":
                li.platform="Telegram";
                if(seg.length>0){
                    String f=seg[0];
                    if("s".equals(f)&&seg.length>1) li.username=seg[1];
                    else if(!reserved(f,"joinchat","addstickers","share")
                            &&!f.startsWith("+")) li.username=f;
                }
                break;
            case "x.com": case "twitter.com":
                li.platform="X";
                if(seg.length>0&&!reserved(seg[0],"home","explore",
                        "notifications","messages","i","search","settings",
                        "compose","intent","share","login","signup"))
                    li.username=seg[0];
                break;
            case "youtube.com": case "youtu.be":
            case "music.youtube.com": case "youtube-nocookie.com":
                li.platform="YouTube";
                if(seg.length>0){
                    String f=seg[0];
                    if(f.startsWith("@")) li.username=f;
                    else if((reserved(f,"channel","c","user"))
                            &&seg.length>1) li.username=f+"/"+seg[1];
                    // watch/shorts/live links carry no channel handle
                }
                break;
            case "facebook.com": case "fb.com": case "fb.watch":
            case "facebook.me":
                li.platform="Facebook";
                if(seg.length>0){
                    String f=seg[0];
                    if("profile.php".equals(f)){
                        Matcher m=Pattern.compile("(?:^|&)id=(\\d+)")
                            .matcher(query);
                        if(m.find()) li.username=m.group(1);
                    }else if(reserved(f,"pages","people")&&seg.length>1)
                        li.username=seg[seg.length-1];
                    else if(reserved(f,"groups")&&seg.length>1)
                        li.username=seg[1];
                    else if(!reserved(f,"watch","reel","reels","share",
                            "login","photo","photos","videos","events",
                            "marketplace","gaming","stories"))
                        li.username=f;
                }
                break;
            case "instagram.com": case "instagr.am":
                li.platform="Instagram";
                if(seg.length>0&&!reserved(seg[0],"p","reel","reels",
                        "stories","explore","accounts","direct","tv"))
                    li.username=seg[0];
                break;
            case "tiktok.com": case "vm.tiktok.com": case "vt.tiktok.com":
                li.platform="TikTok";
                for(String g:seg) if(g.startsWith("@")){
                    li.username=g.substring(1); break;
                }
                break;
            default:
                li.platform="Other";
                li.username=url; // keep the link itself
                li.nameGuess=prettyName(host.replaceAll(
                    "\\.(com|net|org|io|co|me|app|site|online)$",""));
                return li;
        }
        li.nameGuess=prettyName(li.username);
        return li;
    }

    /** Public page URL for a parsed link (title fetch target). */
    private static String publicUrl(LinkInfo li){
        String u=li.username;
        switch(li.platform){
            case "Telegram":
                return u.isEmpty()?li.url:"https://t.me/"+u;
            case "X":
                return u.isEmpty()?li.url:"https://x.com/"+u;
            case "YouTube":
                if(u.isEmpty()) return li.url;
                return "https://www.youtube.com/"
                    +(u.startsWith("@")||u.contains("/")?u:"@"+u);
            case "Facebook":
                if(u.isEmpty()) return li.url;
                if(u.matches("\\d+"))
                    return "https://www.facebook.com/profile.php?id="+u;
                return "https://www.facebook.com/"+u;
            case "Instagram":
                return u.isEmpty()?li.url
                    :"https://www.instagram.com/"+u+"/";
            case "TikTok":
                return u.isEmpty()?li.url:"https://www.tiktok.com/@"+u;
            default:
                return li.url;
        }
    }

    private static String htmlUnescape(String s){
        return s.replace("&amp;","&").replace("&quot;","\"")
            .replace("&#39;","'").replace("&apos;","'")
            .replace("&lt;","<").replace("&gt;",">")
            .replace("&nbsp;"," ").trim();
    }
    private static String metaTitle(String html,String key){
        Matcher m=Pattern.compile(
            "<meta[^>]+(?:property|name)=\""+key
            +"\"[^>]+content=\"([^\"]*)\"",
            Pattern.CASE_INSENSITIVE).matcher(html);
        if(m.find()) return htmlUnescape(m.group(1));
        m=Pattern.compile(
            "<meta[^>]+content=\"([^\"]*)\"[^>]+(?:property|name)=\""
            +key+"\"",Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find()?htmlUnescape(m.group(1)):"";
    }
    /** Strip platform decorations: "Name (@u) on X" -> "Name". */
    static String cleanTitle(String title,String platform){
        if(title==null) return "";
        String s=title.trim();
        s=s.replaceAll("\\s*\\(@[^)]*\\)\\s*"," ").trim();
        s=s.replaceAll("(?i)\\s*(\\||•|-|–|—)\\s*(Facebook|Instagram|"
            +"TikTok|YouTube|X|Twitter|Telegram).*$","");
        s=s.replaceAll("(?i)\\s+on\\s+(X|Twitter|TikTok|Facebook|"
            +"Instagram|YouTube|Telegram)$","");
        s=s.replaceAll("(?i)\\s*•\\s*Instagram.*$","");
        s=s.replaceAll("\\s+"," ").trim();
        String l=s.toLowerCase(Locale.US);
        if(s.isEmpty()||l.equals("telegram")||l.equals("x")
                ||l.equals("instagram")||l.equals("facebook")
                ||l.equals("youtube")||l.equals("tiktok")
                ||l.equals("twitter")||l.startsWith("log in")
                ||l.startsWith("login")||l.startsWith("just a moment")
                ||l.contains("attention required")
                ||l.contains("captcha")||l.startsWith("error")
                ||l.equals("page not found")) return "";
        return s;
    }

    /**
     * Best-effort real display name from the public page title
     * (og:title / twitter:title / <title>). "" when the platform
     * blocks it (login wall etc.) — caller keeps the name guess.
     * Also fills li.username when a short/redirect link resolves
     * to the real profile. Background thread only.
     */
    public static String fetchPublicName(LinkInfo li){
        try{
            String[] finalUrl=new String[1];
            String html=getHead(publicUrl(li),finalUrl);
            if(li.username.isEmpty()&&finalUrl[0]!=null
                    &&!finalUrl[0].equals(publicUrl(li))){
                LinkInfo resolved=parseLink(finalUrl[0]);
                if(!resolved.username.isEmpty()
                        &&!"Other".equals(resolved.platform)){
                    li.username=resolved.username;
                    if(li.nameGuess.isEmpty())
                        li.nameGuess=resolved.nameGuess;
                }
            }
            String title=metaTitle(html,"og:title");
            if(title.isEmpty()) title=metaTitle(html,"twitter:title");
            if(title.isEmpty()){
                Matcher m=Pattern.compile("<title[^>]*>([^<]*)</title>",
                    Pattern.CASE_INSENSITIVE).matcher(html);
                if(m.find()) title=htmlUnescape(m.group(1));
            }
            return cleanTitle(title,li.platform);
        }catch(Exception e){ return ""; }
    }

    /** Extract a bare handle from @name, a profile URL, or plain name. */
    public static String handle(String platform,String username){
        if(username==null) return "";
        String u=username.trim();
        if(u.isEmpty()) return "";
        // full URL -> last meaningful path segment(s)
        String low=u.toLowerCase(Locale.US);
        if(low.contains("youtube.com/")){
            int i=low.indexOf("youtube.com/")+12;
            String rest=u.substring(i);
            return rest.replaceAll("[?#].*$","").replaceAll("/+$","");
            // keeps @handle, channel/UC..., c/name, user/name
        }
        if(low.contains("t.me/")){
            u=u.substring(low.indexOf("t.me/")+5);
        }else if(low.contains("://")){
            int i=u.indexOf("://")+3;
            String rest=u.substring(i);
            int slash=rest.indexOf('/');
            u=slash>=0?rest.substring(slash+1):"";
        }
        u=u.replaceAll("[?#].*$","").replaceAll("/+$","");
        if(u.contains("/")) u=u.substring(u.lastIndexOf('/')+1);
        if(u.startsWith("@")) u=u.substring(1);
        return u.trim();
    }

    public static Result fetch(Db.Account a){
        Result r=new Result();
        String h=handle(a.platform,a.username);
        if(h.isEmpty()){ r.error="no username/link"; return r; }
        try{
            switch(a.platform){
                case "Telegram": return telegram(h);
                case "YouTube": return youtube(h);
                case "TikTok": return generic(
                    "https://www.tiktok.com/@"+h,"TikTok public page",
                    new String[]{"\"followerCount\"\\s*:\\s*(\\d+)",
                                 "\"followers\"\\s*:\\s*\"?([\\d.,]+[KMB]?)\"?"});
                case "Instagram": return generic(
                    "https://www.instagram.com/"+h+"/","Instagram public page",
                    new String[]{"\"edge_followed_by\"\\s*:\\s*\\{\\s*\"count\"\\s*:\\s*(\\d+)",
                                 "([\\d.,]+[KMB]?)\\s+Followers"});
                case "Facebook": return generic(
                    "https://www.facebook.com/"+h,"Facebook public page",
                    new String[]{"\"followers_count\"\\s*:\\s*(\\d+)",
                                 "([\\d.,]+[KMB]?)\\s+followers"});
                case "X": return generic(
                    "https://x.com/"+h,"X public page",
                    new String[]{"\"followers_count\"\\s*:\\s*(\\d+)",
                                 "([\\d.,]+[KMB]?)\\s+Followers"});
                default: r.error="manual only"; return r;
            }
        }catch(Exception e){
            r.error=e.getClass().getSimpleName()+": "+e.getMessage();
            return r;
        }
    }

    private static Result telegram(String h) throws Exception{
        // Public preview page carries the counter; plain t.me is fallback.
        String[] urls={"https://t.me/s/"+h,"https://t.me/"+h};
        String lastErr="not found";
        for(String url:urls){
            try{
                String html=get(url);
                // <span class="counter_value">12.3K</span>
                // <span class="counter_type">subscribers</span>
                Matcher m=Pattern.compile(
                    "counter_value\">\\s*([\\d.,]+[KMB]?)\\s*</span>\\s*"
                    +"<span class=\"counter_type\">\\s*(subscribers|members)",
                    Pattern.CASE_INSENSITIVE).matcher(html);
                if(m.find()) return parsed(m.group(1),"Telegram public page");
                m=Pattern.compile("([\\d.,]+[KMB]?)\\s+(subscribers|members)\\b",
                    Pattern.CASE_INSENSITIVE).matcher(html);
                if(m.find()) return parsed(m.group(1),"Telegram public page");
                lastErr="counter not on page (private or wrong username?)";
            }catch(Exception e){ lastErr=e.getMessage(); }
        }
        Result r=new Result(); r.error=lastErr; return r;
    }

    private static Result youtube(String h) throws Exception{
        String url;
        if(h.startsWith("@")) url="https://www.youtube.com/"+h;
        else if(h.startsWith("channel/")||h.startsWith("c/")||h.startsWith("user/"))
            url="https://www.youtube.com/"+h;
        else if(h.startsWith("UC")&&h.length()>=20)
            url="https://www.youtube.com/channel/"+h;
        else url="https://www.youtube.com/@"+h;
        String html=get(url);
        String[] pats={
            "\"subscriberCountText\"\\s*:\\s*\\{\\s*\"simpleText\"\\s*:\\s*\"([\\d.,]+[KMB]?)\\s+subscribers\"",
            "\"subscriberCountText\"\\s*:\\s*\\{[^}]*\"label\"\\s*:\\s*\"([\\d.,]+[KMB]?)\\s+subscribers\"",
            // mobile page subtitle: "@handle \u2022 46.9M subscribers"
            "\u2022[^0-9]{0,16}([\\d.,]+[KMB]?)\\s+subscribers",
            "([\\d.,]+[KMB]?)\\s+subscribers"};
        for(String p:pats){
            Matcher m=Pattern.compile(p,Pattern.CASE_INSENSITIVE).matcher(html);
            if(m.find()) return parsed(m.group(1),"YouTube public page");
        }
        Result r=new Result();
        r.error="subscriber count not on page (hidden or wrong handle?)";
        return r;
    }

    private static Result generic(String url,String source,String[] pats){
        try{
            String html=get(url);
            for(String p:pats){
                Matcher m=Pattern.compile(p,Pattern.CASE_INSENSITIVE).matcher(html);
                if(m.find()){
                    Result r=parsed(m.group(1),source);
                    if(r.ok) return r;
                }
            }
            Result r=new Result();
            r.error="login/API needed — enter manually";
            return r;
        }catch(Exception e){
            Result r=new Result(); r.error="login/API needed — enter manually";
            return r;
        }
    }

    /** "12,345" exact; "12.3K"/"1.23M" approximate. */
    static Result parsed(String raw,String source){
        Result r=new Result(); r.source=source;
        if(raw==null){ r.error="empty"; return r; }
        String s=raw.trim().replace(",","");
        try{
            char last=s.isEmpty()?' ':Character.toUpperCase(s.charAt(s.length()-1));
            double mult=1;
            if(last=='K'||last=='M'||last=='B'){
                mult=last=='K'?1_000:last=='M'?1_000_000:1_000_000_000;
                s=s.substring(0,s.length()-1);
                r.approx=true;
            }
            double v=Double.parseDouble(s);
            r.count=Math.round(v*mult);
            r.ok=r.count>=0;
            if(!r.ok) r.error="bad count";
        }catch(Exception e){ r.error="unparseable: "+raw; }
        return r;
    }

    private static String get(String url) throws Exception{
        return getCapped(url,2_500_000,null);
    }
    /** Head-only fetch for page titles; reports the final URL after
     *  redirects so short links can reveal the real username. */
    private static String getHead(String url,String[] finalUrlOut)
            throws Exception{
        return getCapped(url,700_000,finalUrlOut);
    }
    private static String getCapped(String url,int cap,
            String[] finalUrlOut) throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
            +"(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept-Language","en-US,en;q=0.9");
        int code=c.getResponseCode();
        if(finalUrlOut!=null&&c.getURL()!=null)
            finalUrlOut[0]=c.getURL().toString();
        InputStream in=code>=200&&code<400?c.getInputStream():c.getErrorStream();
        if(in==null) throw new Exception("HTTP "+code);
        StringBuilder sb=new StringBuilder();
        try(BufferedReader br=new BufferedReader(
                new InputStreamReader(in,StandardCharsets.UTF_8))){
            char[] buf=new char[8192]; int n;
            // Cap the read: counters/titles sit early; avoids huge pages.
            while((n=br.read(buf))!=-1){
                sb.append(buf,0,n);
                if(sb.length()>cap) break;
            }
        }finally{ c.disconnect(); }
        if(code<200||code>=400) throw new Exception("HTTP "+code);
        return sb.toString();
    }

    /** Apply a successful fetch: upsert today's entry, stamp account.
     *  Returns delta vs previous latest count, or Long.MIN_VALUE if
     *  this is the first count / nothing was recorded. An approximate
     *  fetch never overwrites today's exact manual entry. */
    public static long apply(android.content.Context ctx,Db.Account a,Result r){
        if(!r.ok) return Long.MIN_VALUE;
        Db db=Db.get(ctx);
        List<Db.Entry> es=db.entries(a.id);
        Db.Entry last=Db.latest(es);
        long prev=last==null?Long.MIN_VALUE:last.count;
        String today=Db.today();
        boolean manualToday=last!=null&&today.equals(last.date)
            &&"manual".equals(last.source);
        boolean recorded=false;
        if(!(r.approx&&manualToday)){
            db.upsertEntry(a.id,today,r.count,"auto");
            recorded=true;
        }
        a.lastUpdated=System.currentTimeMillis();
        a.lastSource=r.source+(r.approx?" (approx)":"");
        db.updateAccount(a);
        if(!recorded||prev==Long.MIN_VALUE) return Long.MIN_VALUE;
        // delta only meaningful if previous entry was before today,
        // or today's value actually changed from a same-day earlier one
        return r.count-prev;
    }

    /** Fetch every auto-enabled account sequentially (background thread). */
    public static List<String> refreshAll(android.content.Context ctx,Progress p){
        List<String> changes=new ArrayList<>();
        for(Db.Account a:Db.get(ctx).accounts()){
            if(a.autoFetch==0||!attemptable(a.platform)
                    ||handle(a.platform,a.username).isEmpty()) continue;
            Result r=fetch(a);
            if(r.ok){
                long delta=apply(ctx,a,r);
                if(delta!=Long.MIN_VALUE&&delta!=0)
                    changes.add(a.name+" ("+a.platform+"): "
                        +(delta>0?"+"+delta:String.valueOf(delta))
                        +" → "+r.count);
            }
            if(p!=null) p.onOne(a.name,r);
        }
        return changes;
    }
}
