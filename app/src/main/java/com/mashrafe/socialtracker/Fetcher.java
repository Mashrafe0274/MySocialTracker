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
    public interface Progress{
        void onOne(String name,Result r);
        default void onProgress(int done,int total,String name){}
    }
    // ---- cancellation + overlap guard (v1.5) ----
    public static class CancelToken{
        public volatile boolean cancelled;
        final java.util.Set<HttpURLConnection> conns=
            java.util.Collections.synchronizedSet(
                new java.util.HashSet<>());
        public void cancel(){
            cancelled=true;
            synchronized(conns){
                for(HttpURLConnection c:new ArrayList<>(conns))
                    try{ c.disconnect(); }catch(Exception ignored){}
            }
        }
    }
    private static final ThreadLocal<CancelToken> TL=new ThreadLocal<>();
    public static void setToken(CancelToken t){ TL.set(t); }
    public static boolean isCancelled(){
        CancelToken t=TL.get(); return t!=null&&t.cancelled;
    }
    private static final java.util.concurrent.atomic.AtomicBoolean
        REFRESHING=new java.util.concurrent.atomic.AtomicBoolean(false);
    public static boolean isRefreshing(){ return REFRESHING.get(); }
    /** User setting: allow the third-party X public API (FxEmbed).
     *  Off = only x.com itself is contacted. */
    public static volatile boolean useXPublicApi=true;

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
        // filled by fetchLinkInfo() from the public page (v1.2)
        public String name="", imageUrl="";
        public long count=-1; public boolean countApprox;
    }
    // Public pages answer very differently per visitor type:
    // X/Facebook/TikTok only expose og: name+picture to link-preview
    // crawlers, Telegram hides them from desktop browsers, YouTube
    // header data sits in the mobile page. So autofill/count try
    // several visitor types until name+picture+count are found.
    static final String UA_BOT=
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)";
    static final String UA_MOBILE=
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
        +"(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    static final String UA_DESKTOP=
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
        +"(KHTML, like Gecko) Chrome/124.0 Safari/537.36";
    static String[] uasFor(String platform){
        switch(platform){
            case "Telegram": return new String[]{UA_MOBILE,UA_BOT};
            case "YouTube": return new String[]{UA_MOBILE,UA_DESKTOP,UA_BOT};
            case "TikTok": return new String[]{UA_MOBILE,UA_BOT};
            case "X": case "Facebook": return new String[]{UA_BOT,UA_MOBILE};
            case "Instagram":
                return new String[]{UA_BOT,UA_MOBILE,UA_DESKTOP};
            default: return new String[]{UA_BOT,UA_DESKTOP,UA_MOBILE};
        }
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
                            "marketplace","gaming","stories","groups",
                            "pages","people","profile.php","search",
                            "notifications","messages","settings"))
                        li.username=f;
                }
                break;
            case "instagram.com": case "instagr.am":
                li.platform="Instagram";
                if(seg.length>0&&!reserved(seg[0],"p","reel","reels",
                        "stories","explore","accounts","direct","tv",
                        "challenge","music","live"))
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

    static String enc(String seg){
        try{ return java.net.URLEncoder.encode(seg,"UTF-8")
                .replace("+","%20"); }
        catch(Exception e){ return seg; }
    }
    /** Public page URL for a parsed link (title fetch target). */
    private static String publicUrl(LinkInfo li){
        String u=li.username;
        switch(li.platform){
            case "Telegram":
                return u.isEmpty()?li.url:"https://t.me/"+enc(u);
            case "X":
                return u.isEmpty()?li.url:"https://x.com/"+enc(u);
            case "YouTube":
                if(u.isEmpty()) return li.url;
                String path=u.startsWith("@")||u.contains("/")?u:"@"+u;
                StringBuilder sb=new StringBuilder();
                for(String seg:path.split("/")){
                    if(sb.length()>0) sb.append('/');
                    sb.append(seg.startsWith("@")?"@"+enc(seg.substring(1))
                        :enc(seg));
                }
                return "https://www.youtube.com/"+sb;
            case "Facebook":
                if(u.isEmpty()) return li.url;
                if(u.matches("\\d+"))
                    return "https://www.facebook.com/profile.php?id="+u;
                return "https://www.facebook.com/"+enc(u);
            case "Instagram":
                return u.isEmpty()?li.url
                    :"https://www.instagram.com/"+enc(u)+"/";
            case "TikTok":
                return u.isEmpty()?li.url:"https://www.tiktok.com/@"+enc(u);
            default:
                return li.url;
        }
    }

    private static String htmlUnescape(String s){
        if(s==null) return "";
        s=s.replace("\\u0026","&").replace("\\x22","\"");
        Matcher num=Pattern.compile("&#(x?[0-9a-fA-F]+);").matcher(s);
        StringBuffer sb=new StringBuffer();
        while(num.find()){
            try{
                String g=num.group(1);
                int cp=g.startsWith("x")||g.startsWith("X")
                    ?Integer.parseInt(g.substring(1),16)
                    :Integer.parseInt(g);
                num.appendReplacement(sb,Matcher.quoteReplacement(
                    new String(Character.toChars(cp))));
            }catch(Exception e){
                num.appendReplacement(sb,"");
            }
        }
        num.appendTail(sb);
        return sb.toString().replace("&amp;","&").replace("&quot;","\"")
            .replace("&#39;","'").replace("&apos;","'")
            .replace("&lt;","<").replace("&gt;",">")
            .replace("&nbsp;"," ").trim();
    }
    /** All og:/twitter: meta tags, any attribute order/quote style. */
    static java.util.Map<String,String> metaMap(String html){
        java.util.Map<String,String> out=new java.util.HashMap<>();
        Matcher tags=Pattern.compile("<meta\\b[^>]*>",
            Pattern.CASE_INSENSITIVE).matcher(html);
        Pattern attr=Pattern.compile(
            "(property|name|content)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
            Pattern.CASE_INSENSITIVE);
        while(tags.find()){
            String key=null,val=null;
            Matcher am=attr.matcher(tags.group());
            while(am.find()){
                String v=am.group(2)!=null?am.group(2):am.group(3);
                if("content".equalsIgnoreCase(am.group(1))) val=v;
                else key=v;
            }
            if(key!=null&&val!=null&&!out.containsKey(key.toLowerCase(Locale.US)))
                out.put(key.toLowerCase(Locale.US),htmlUnescape(val));
        }
        return out;
    }
    /** Strip platform decorations: "Name (@u) on X" -> "Name". */
    static String cleanTitle(String title,String platform){
        return cleanTitle(title,platform,false);
    }
    static String cleanTitle(String title,String platform,boolean fromOg){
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
        if(s.isEmpty()||(!fromOg&&(l.equals("telegram")||l.equals("x")
                ||l.equals("instagram")||l.equals("facebook")
                ||l.equals("youtube")||l.equals("tiktok")
                ||l.equals("twitter")))||l.startsWith("log in")
                ||l.startsWith("login")||l.startsWith("just a moment")
                ||l.contains("attention required")
                ||l.contains("captcha")||l.startsWith("error")
                ||l.equals("page not found")) return "";
        return s;
    }

    /**
     * Best-effort REAL display name + profile picture + follower
     * count from the public page. Tries several visitor types
     * (link-preview crawler / mobile / desktop) because platforms
     * expose og: data to some and login walls to others; stops as
     * soon as name, picture and count are all found. Whatever is
     * found is written into li (name/imageUrl/count); the caller
     * falls back to the username guess / manual count for the rest.
     * Background thread only.
     */

    // ---------- X public count (v1.3) ----------
    // X's own public page hides the count behind login and the old
    // syndication follow-button JSON now returns empty for many
    // accounts, so try, in order: FxEmbed public profile API
    // (api.fxtwitter.com/2/profile/<handle>, no key/login; exact
    // name+avatar+followers when it answers), legacy /<handle>,
    // then syndication info.json. FxEmbed is sometimes degraded
    // (404 for real accounts) — callers retry on refresh and the
    // manual count remains the honest fallback.
    static String jsonStr(String json,String key){
        Matcher m=Pattern.compile("\""+key+"\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .matcher(json);
        if(!m.find()) return "";
        String v=m.group(1).replace("\\/","/").replace("\\\"","\"")
            .replace("\\n"," ").replace("\\\\","\\");
        Matcher um=Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(v);
        StringBuffer sb=new StringBuffer();
        while(um.find()) um.appendReplacement(sb,Matcher.quoteReplacement(
            String.valueOf((char)Integer.parseInt(um.group(1),16))));
        um.appendTail(sb);
        return htmlUnescape(sb.toString());
    }
    static long jsonLong(String json,String key){
        Matcher m=Pattern.compile("\""+key+"\"\\s*:\\s*(\\d+)").matcher(json);
        if(!m.find()) return -1;
        try{ return Long.parseLong(m.group(1)); }catch(Exception e){ return -1; }
    }
    /** Fill li from X public APIs. True if count found. */
    static boolean fetchXPublic(LinkInfo li){
        if(!useXPublicApi) return false;
        String h=handle("X",li.username);
        if(h.isEmpty()) return false;
        String[] urls={
            "https://api.fxtwitter.com/2/profile/"+enc(h),
            "https://cdn.syndication.twimg.com/widgets/followbutton/"
                +"info.json?lang=en&screen_names="+enc(h)};
        for(String url:urls){
            if(li.count>=0&&!li.name.isEmpty()&&!li.imageUrl.isEmpty())
                break;
            try{
                String json=getCapped(url,400_000,null,
                    "MySocialTracker/1.5 (Android)");
                if(json==null||json.trim().isEmpty()) continue;
                long followers=jsonLong(json,"followers");
                if(followers<0) followers=jsonLong(json,"followers_count");
                if(followers>=0&&li.count<0){
                    li.count=followers; li.countApprox=false;
                }
                if(li.name.isEmpty()){
                    String n=jsonStr(json,"name");
                    if(!n.isEmpty()) li.name=n;
                }
                if(li.imageUrl.isEmpty()){
                    String img=jsonStr(json,"avatar_url");
                    if(img.isEmpty())
                        img=jsonStr(json,"profile_image_url_https");
                    if(img.startsWith("http"))
                        li.imageUrl=img.replace("_normal.","_400x400.");
                }
            }catch(Exception ignored){ /* next public source */ }
        }
        return li.count>=0;
    }

    public static LinkInfo fetchLinkInfo(LinkInfo li){
        if("X".equals(li.platform)){
            fetchXPublic(li);
            if(li.count>=0&&!li.name.isEmpty()&&!li.imageUrl.isEmpty())
                return li;
        }
        String url=publicUrl(li);
        // two passes: Telegram sometimes serves a bare page with
        // no name/picture/count; a short pause + retry fixes it
        for(int pass=0;pass<2;pass++){
         if(isCancelled()) break;
         if(pass>0){
            if(!li.name.isEmpty()&&!li.imageUrl.isEmpty()&&li.count>=0)
                break;
            if(!"Telegram".equals(li.platform)) break;
            try{ Thread.sleep(600); }catch(Exception ignored){}
         }
         for(String ua:uasFor(li.platform)){
            if(!li.name.isEmpty()&&!li.imageUrl.isEmpty()&&li.count>=0)
                break;
            try{
                String[] finalUrl=new String[1];
                String html=getCapped(url,1_600_000,finalUrl,ua);
                if(li.username.isEmpty()&&finalUrl[0]!=null
                        &&!finalUrl[0].equals(url)){
                    LinkInfo resolved=parseLink(finalUrl[0]);
                    if(!resolved.username.isEmpty()
                            &&!"Other".equals(resolved.platform)){
                        li.username=resolved.username;
                        if(li.nameGuess.isEmpty())
                            li.nameGuess=resolved.nameGuess;
                    }
                }
                java.util.Map<String,String> meta=metaMap(html);
                if(li.name.isEmpty()){
                    String title=meta.getOrDefault("og:title","");
                    boolean og=!title.isEmpty();
                    if(title.isEmpty())
                        title=meta.getOrDefault("twitter:title","");
                    if(title.isEmpty()){
                        Matcher m=Pattern.compile(
                            "tgme_page_title\"[^>]*>\\s*<span[^>]*>([^<]+)",
                            Pattern.CASE_INSENSITIVE).matcher(html);
                        if(m.find()){ title=htmlUnescape(m.group(1)); og=true; }
                    }
                    if(title.isEmpty()){
                        Matcher m=Pattern.compile(
                            "<title[^>]*>([^<]*)</title>",
                            Pattern.CASE_INSENSITIVE).matcher(html);
                        if(m.find()) title=htmlUnescape(m.group(1));
                    }
                    li.name=cleanTitle(title,li.platform,og);
                }
                if(li.imageUrl.isEmpty()){
                    String img=meta.getOrDefault("og:image","");
                    if(img.isEmpty()) img=meta.getOrDefault("og:image:url","");
                    if(img.isEmpty())
                        img=meta.getOrDefault("twitter:image","");
                    if(img.isEmpty())
                        img=meta.getOrDefault("twitter:image:src","");
                    // X twitter:image is the banner; og:image (above)
                    // is the profile picture, so it wins when present.
                    if(img.isEmpty()){
                        Matcher m=Pattern.compile(
                            "tgme_page_photo_image\"[^>]*src=\"([^\"]+)\"",
                            Pattern.CASE_INSENSITIVE).matcher(html);
                        if(m.find()) img=htmlUnescape(m.group(1));
                    }
                    if(img.startsWith("//")) img="https:"+img;
                    else if(img.startsWith("/")){
                        try{ java.net.URI base=new java.net.URI(url);
                            img=base.getScheme()+"://"+base.getHost()+img;
                        }catch(Exception ignored){}
                    }
                    if(img.startsWith("http")) li.imageUrl=img;
                }
                if(li.count<0){
                    Result r=parseCount(li.platform,html,meta);
                    if(r.ok){ li.count=r.count; li.countApprox=r.approx; }
                }
            }catch(Exception ignored){ /* try next visitor type */ }
         }
        }
        return li;
    }
    public static String fetchPublicName(LinkInfo li){
        return fetchLinkInfo(li).name;
    }

    /** Count from one fetched public page (platform-aware anchors,
     *  so a recommended channel's count is never picked up). */
    static Result parseCount(String platform,String html,
            java.util.Map<String,String> meta){
        String desc=meta==null?"":meta.getOrDefault("og:description","");
        String norm=html.replace("\\x22","\"");
        String[][] tries;
        switch(platform){
            case "Telegram":
                tries=new String[][]{
                    {"tgme_page_extra\">\\s*([\\d.,]+[KMB]?)\\s+(?:subscribers|members)",""},
                    {"counter_value\">\\s*([\\d.,]+[KMB]?)\\s*</span>\\s*"
                     +"<span class=\"counter_type\">\\s*(?:subscribers|members)",""},
                    {"([\\d.,]+[KMB]?)\\s+(?:subscribers|members)\\b",""}};
                break;
            case "YouTube":
                // header metadata row of THIS channel; generic
                // "N subscribers" would match recommended channels.
                tries=new String[][]{
                    {"\"metadataParts\":\\[\\{\"text\":\\{\"content\":\""
                     +"([\\d.,]+[KMB]?) subscribers\"",""},
                    {"\"content\":\"@[^\\\"]*\"[\\s\\S]{0,400}?"
                     +"\"content\":\"([\\d.,]+[KMB]?) subscribers\"",""}};
                break;
            case "Facebook":
                tries=new String[][]{
                    {"([\\d.,]+[KMB]?) followers","desc"},
                    {"\"followers_count\"\\s*:\\s*(\\d+)",""}};
                break;
            case "TikTok":
                tries=new String[][]{
                    {"\"followerCount\"\\s*:\\s*(\\d+)",""},
                    {"([\\d.,]+[KMB]?) Followers","desc"}};
                break;
            case "Instagram":
                tries=new String[][]{
                    {"([\\d.,]+[KMB]?) Followers","desc"},
                    {"\"edge_followed_by\"\\s*:\\s*\\{\\s*\"count\"\\s*:\\s*(\\d+)",""}};
                break;
            case "X":
                tries=new String[][]{
                    {"\"followers_count\"\\s*:\\s*(\\d+)",""},
                    {"([\\d.,]+[KMB]?) Followers","desc"}};
                break;
            default:
                return new Result();
        }
        for(String[] t:tries){
            String src="desc".equals(t[1])?desc:norm;
            if(src.isEmpty()) continue;
            Matcher m=Pattern.compile(t[0],Pattern.CASE_INSENSITIVE)
                .matcher(src);
            if(m.find()){
                Result r=parsed(m.group(1),platform+" public page");
                if(r.ok) return r;
            }
        }
        Result r=new Result();
        r.error="count not on public page (login/API may be needed)";
        return r;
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
        String h=handle(a.platform,a.username);
        if(h.isEmpty()){ Result r=new Result();
            r.error="no username/link"; return r; }
        if(!attemptable(a.platform)){ Result r=new Result();
            r.error="manual only"; return r; }
        LinkInfo li=new LinkInfo();
        li.isLink=true; li.platform=a.platform; li.username=h;
        li.url=publicUrl(li);
        String lastErr="count not on public page (login/API may be needed)";
        if("X".equals(a.platform)){
            LinkInfo xli=new LinkInfo();
            xli.isLink=true; xli.platform="X"; xli.username=h;
            if(fetchXPublic(xli)){
                Result r=new Result(); r.ok=true; r.count=xli.count;
                r.approx=false; r.source="X public profile API";
                return r;
            }
            lastErr="X public API did not answer (retry/manual)";
        }
        for(String ua:uasFor(a.platform)){
            if(isCancelled()) break;
            try{
                String html=getCapped(li.url,1_600_000,null,ua);
                Result r=parseCount(a.platform,html,metaMap(html));
                if(r.ok) return r; // approx is honest; no re-fetch hunt
                lastErr=r.error;
            }catch(Exception e){ lastErr=e.getMessage(); }
        }
        Result r=new Result(); r.error=lastErr; return r;
    }

    /** "12,345" exact; "12.3K"/"1.23M" approximate. */
    static Result parsed(String raw,String source){
        Result r=new Result(); r.source=source;
        if(raw==null){ r.error="empty"; return r; }
        String s=raw.trim().replace(" ","").replace("\u00a0","");
        if(s.startsWith("-")||s.startsWith("+")) s=s.substring(1);
        // "12,345" thousands vs "12,3K" decimal comma
        if(s.matches("\\d{1,3}(,\\d{3})+([KMBkmb])?")) s=s.replace(",","");
        else if(s.matches("\\d+,\\d+([KMBkmb])?")) s=s.replace(",",".");
        else s=s.replace(",","");
        try{
            char last=s.isEmpty()?' ':Character.toUpperCase(s.charAt(s.length()-1));
            double mult=1;
            if(last=='K'||last=='M'||last=='B'){
                mult=last=='K'?1_000:last=='M'?1_000_000:1_000_000_000;
                s=s.substring(0,s.length()-1);
                r.approx=true;
            }
            double v=Double.parseDouble(s);
            if(v<0||v>1e12) throw new Exception("range");
            r.count=Math.round(v*mult);
            r.ok=r.count>=0;
            if(!r.ok) r.error="bad count";
        }catch(Exception e){ r.error="unparseable: "+raw; }
        return r;
    }

    private static String getCapped(String url,int cap,
            String[] finalUrlOut,String ua) throws Exception{
        if(isCancelled()) throw new Exception("cancelled");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        CancelToken tok=TL.get();
        if(tok!=null) tok.conns.add(c);
        c.setConnectTimeout(6000); c.setReadTimeout(8000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent",ua);
        // NOTE: no Accept header — Telegram serves a bare "Contact"
        // page (no name/picture/count) when Accept is present.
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
        }finally{ c.disconnect();
            if(tok!=null) tok.conns.remove(c); }
        if(isCancelled()) throw new Exception("cancelled");
        if(code<200||code>=400) throw new Exception("HTTP "+code);
        return sb.toString();
    }

    /** Apply a successful fetch: upsert today's entry, stamp account.
     *  Returns [delta, prevCount, recorded(1/0)]. A manual entry made
     *  today is NEVER overwritten by auto-fetch (exact or approx). */
    public static long[] applyEx(android.content.Context ctx,Db.Account a,Result r){
        if(!r.ok) return new long[]{Long.MIN_VALUE,-1,0};
        Db db=Db.get(ctx);
        List<Db.Entry> es=db.entries(a.id);
        Db.Entry last=Db.latest(es);
        long prev=last==null?-1:last.count;
        String today=Db.today();
        Db.Entry todayE=db.entryOn(a.id,today);
        boolean manualToday=todayE!=null&&"manual".equals(todayE.source);
        boolean recorded=false;
        if(!manualToday){
            db.upsertEntry(a.id,today,r.count,"auto");
            recorded=true;
        }
        a.lastUpdated=System.currentTimeMillis();
        a.lastSource=r.source+(r.approx?" (approx)":"")
            +(manualToday?" • manual kept":"");
        db.updateAccount(a);
        long delta=(recorded&&prev>=0)?r.count-prev:Long.MIN_VALUE;
        return new long[]{delta,prev,recorded?1:0};
    }
    public static long apply(android.content.Context ctx,Db.Account a,Result r){
        return applyEx(ctx,a,r)[0];
    }

    public static class RefreshOutcome{
        public List<String> changes=new ArrayList<>();
        public List<String> alerts=new ArrayList<>(); // milestone/sudden
        public int ok=0,failed=0,total=0;
        public boolean cancelled=false,alreadyRunning=false;
    }

    /** One account: ONE public-page fetch gives name+picture+count
     *  together (no duplicate fetch for repair then count). */
    static Result fetchOne(android.content.Context ctx,Db.Account a){
        String h=handle(a.platform,a.username);
        LinkInfo li=new LinkInfo();
        li.isLink=true; li.platform=a.platform; li.username=h;
        li.url=publicUrl(li);
        boolean needMeta=(a.imageUrl==null||a.imageUrl.isEmpty())
            ||a.name.equals(prettyName(h));
        if(needMeta||"X".equals(a.platform)){
            fetchLinkInfo(li);
            boolean changed=false;
            if((a.imageUrl==null||a.imageUrl.isEmpty())
                    &&!li.imageUrl.isEmpty()){
                a.imageUrl=li.imageUrl; changed=true;
            }
            if(!li.name.isEmpty()&&a.name.equals(prettyName(h))){
                a.name=li.name; changed=true;
            }
            if(changed) Db.get(ctx).updateAccount(a);
            if(li.count>=0){
                Result r=new Result(); r.ok=true; r.count=li.count;
                r.approx=li.countApprox;
                r.source=a.platform+" public page";
                return r;
            }
            if(isCancelled()){
                Result r=new Result(); r.error="cancelled"; return r;
            }
            // fall through to plain count fetch only if meta fetch
            // found nothing (different UA order may still work)
            if(!needMeta&&!"X".equals(a.platform)) return fetch(a);
            Result r=fetch(a);
            return r;
        }
        return fetch(a);
    }

    /** Parallel refresh (max 5 at once), duplicate platform+handle
     *  fetched once and applied to every copy, cancellable, and
     *  guarded so manual + background never overlap. */
    public static RefreshOutcome refreshAccounts(
            android.content.Context ctx,List<Db.Account> targets,
            Progress p,CancelToken token){
        RefreshOutcome out=new RefreshOutcome();
        List<Db.Account> list=new ArrayList<>();
        for(Db.Account a:targets)
            if(a.autoFetch!=0&&attemptable(a.platform)
                    &&!handle(a.platform,a.username).isEmpty())
                list.add(a);
        out.total=list.size();
        if(list.isEmpty()) return out;
        if(!REFRESHING.compareAndSet(false,true)){
            out.alreadyRunning=true; return out;
        }
        final CancelToken tok=token!=null?token:new CancelToken();
        try{
            // group duplicates: same platform+handle = one fetch
            java.util.Map<String,List<Db.Account>> groups=
                new java.util.LinkedHashMap<>();
            for(Db.Account a:list){
                String key=a.platform+"|"+handle(a.platform,a.username)
                    .toLowerCase(Locale.US);
                List<Db.Account> g=groups.get(key);
                if(g==null){ g=new ArrayList<>(); groups.put(key,g); }
                g.add(a);
            }
            java.util.concurrent.ExecutorService pool=
                java.util.concurrent.Executors.newFixedThreadPool(
                    Math.min(5,groups.size()));
            java.util.concurrent.atomic.AtomicInteger done=
                new java.util.concurrent.atomic.AtomicInteger(0);
            List<java.util.concurrent.Future<?>> futs=new ArrayList<>();
            for(List<Db.Account> g:groups.values()){
                futs.add(pool.submit(()->{
                    setToken(tok);
                    try{
                        if(tok.cancelled) return null;
                        Db.Account first=g.get(0);
                        Result r=fetchOne(ctx,first);
                        for(Db.Account a:g){
                            if(tok.cancelled) break;
                            // share repaired name/picture with copies
                            if(a!=first){
                                if((a.imageUrl==null||a.imageUrl.isEmpty())
                                        &&first.imageUrl!=null
                                        &&!first.imageUrl.isEmpty())
                                    a.imageUrl=first.imageUrl;
                            }
                            if(r.ok){
                                long[] ap=applyEx(ctx,a,r);
                                synchronized(out){ out.ok++; }
                                long delta=ap[0],prev=ap[1];
                                if(delta!=Long.MIN_VALUE&&delta!=0)
                                    synchronized(out){ out.changes.add(
                                        a.name+" ("+a.platform+"): "
                                        +(delta>0?"+"+delta
                                            :String.valueOf(delta))
                                        +" → "+r.count); }
                                if(ap[2]==1&&prev>=0){
                                    for(long m:Db.crossedMilestones(
                                            prev,r.count)){
                                        String key=a.id+":"+m;
                                        java.util.Set<String> seen=new
                                            java.util.HashSet<>(Prefs.sp(ctx)
                                            .getStringSet("milestones_seen",
                                                java.util.Collections.emptySet()));
                                        if(seen.add(key)){
                                            Prefs.sp(ctx).edit()
                                                .putStringSet(
                                                    "milestones_seen",seen)
                                                .apply();
                                            synchronized(out){ out.alerts.add(
                                                "🏆 "+a.name+" ("+a.platform
                                                +") "+m+" milestone! 🎉"); }
                                        }
                                    }
                                    if(prev>0&&Math.abs(delta)>=50
                                            &&Math.abs(delta)*100>=prev*10)
                                        synchronized(out){ out.alerts.add(
                                            (delta>0?"⚡📈 ":"⚡📉 ")+a.name
                                            +" ("+a.platform+") "
                                            +(delta>0?"+"+delta
                                                :String.valueOf(delta))
                                            +" → "+r.count); }
                                }
                            }else synchronized(out){ out.failed++; }
                            if(p!=null) p.onOne(a.name,r);
                            int d=done.incrementAndGet();
                            if(p!=null) p.onProgress(d,out.total,a.name);
                        }
                    }catch(Exception e){
                        synchronized(out){ out.failed+=g.size(); }
                    }finally{ setToken(null); }
                    return null;
                }));
            }
            pool.shutdown();
            for(java.util.concurrent.Future<?> fu:futs){
                try{ fu.get(); }catch(Exception ignored){}
            }
            out.cancelled=tok.cancelled;
            return out;
        }finally{
            REFRESHING.set(false);
        }
    }

    /** Background entry point (kept for Receivers). */
    public static List<String> refreshAll(android.content.Context ctx,Progress p){
        RefreshOutcome o=refreshAccounts(ctx,Db.get(ctx).accounts(),p,null);
        List<String> all=new ArrayList<>(o.alerts);
        all.addAll(o.changes);
        return all;
    }

    /** Download a profile picture (capped, any visitor type that
     *  the CDN accepts). Null on failure. Background thread only. */
    public static android.graphics.Bitmap fetchBitmap(String url){
        if(url==null||!url.startsWith("http")) return null;
        for(String ua:new String[]{UA_DESKTOP,UA_BOT,UA_MOBILE}){
            try{
                HttpURLConnection c=(HttpURLConnection)
                    new URL(url).openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(8000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent",ua);
                if(c.getResponseCode()<200||c.getResponseCode()>=400)
                    continue;
                try(InputStream in=c.getInputStream()){
                    java.io.ByteArrayOutputStream bos=
                        new java.io.ByteArrayOutputStream();
                    byte[] buf=new byte[16384]; int n;
                    while((n=in.read(buf))!=-1){
                        bos.write(buf,0,n);
                        if(bos.size()>3_000_000) break;
                    }
                    byte[] raw=bos.toByteArray();
                    android.graphics.BitmapFactory.Options o=
                        new android.graphics.BitmapFactory.Options();
                    o.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeByteArray(
                        raw,0,raw.length,o);
                    int sample=1;
                    while(Math.max(o.outWidth,o.outHeight)/sample>256)
                        sample*=2;
                    o.inJustDecodeBounds=false; o.inSampleSize=sample;
                    android.graphics.Bitmap bm=android.graphics
                        .BitmapFactory.decodeByteArray(
                            raw,0,raw.length,o);
                    if(bm!=null) return bm;
                }finally{ c.disconnect(); }
            }catch(Exception ignored){}
        }
        return null;
    }
}
