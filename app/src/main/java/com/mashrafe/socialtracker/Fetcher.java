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
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
            +"(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept-Language","en-US,en;q=0.9");
        int code=c.getResponseCode();
        InputStream in=code>=200&&code<400?c.getInputStream():c.getErrorStream();
        if(in==null) throw new Exception("HTTP "+code);
        StringBuilder sb=new StringBuilder();
        try(BufferedReader br=new BufferedReader(
                new InputStreamReader(in,StandardCharsets.UTF_8))){
            char[] buf=new char[8192]; int n;
            // Cap at ~2.5 MB: counters sit early; avoids huge pages.
            while((n=br.read(buf))!=-1){
                sb.append(buf,0,n);
                if(sb.length()>2_500_000) break;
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
