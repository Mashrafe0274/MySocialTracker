package com.mashrafe.socialtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Hand-drawn (Canvas) platform logos + follower line chart.
 *  Original drawings in each platform's recognisable style/colours;
 *  no copied image assets. */
public class Views {

    public static class Logo extends View{
        private String platform="Other";
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        public Logo(Context c,String platform){
            super(c); this.platform=platform==null?"Other":platform;
            setContentDescription(this.platform);
        }
        public void setPlatform(String pl){ platform=pl; invalidate(); }
        @Override protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight(),s=Math.min(w,h);
            float x=(w-s)/2f,y=(h-s)/2f;
            RectF r=new RectF(x,y,x+s,y+s);
            switch(platform){
                case "Telegram": telegram(cv,r,s); break;
                case "X": xLogo(cv,r,s); break;
                case "YouTube": youtube(cv,r,s); break;
                case "Facebook": facebook(cv,r,s); break;
                case "Instagram": instagram(cv,r,s); break;
                case "TikTok": tiktok(cv,r,s); break;
                default: other(cv,r,s);
            }
        }
        private void grad(RectF r,int c1,int c2){
            p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,
                c1,c2,Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
        }
        private void telegram(Canvas cv,RectF r,float s){
            grad(r,0xFF37AEE2,0xFF1E96C8);
            cv.drawCircle(r.centerX(),r.centerY(),s/2f,p); p.setShader(null);
            // paper plane
            Path plane=new Path();
            float cx=r.centerX(),cy=r.centerY();
            plane.moveTo(cx-s*0.30f,cy+s*0.02f);
            plane.lineTo(cx+s*0.32f,cy-s*0.26f);
            plane.lineTo(cx+s*0.16f,cy+s*0.30f);
            plane.lineTo(cx+s*0.02f,cy+s*0.12f);
            plane.lineTo(cx-s*0.12f,cy+s*0.26f);
            plane.lineTo(cx-s*0.08f,cy+s*0.06f);
            plane.close();
            p.setColor(Color.WHITE); p.setStyle(Paint.Style.FILL);
            cv.drawPath(plane,p);
            // fold shade
            Path fold=new Path();
            fold.moveTo(cx-s*0.08f,cy+s*0.06f);
            fold.lineTo(cx+s*0.32f,cy-s*0.26f);
            fold.lineTo(cx+s*0.02f,cy+s*0.12f);
            fold.close();
            p.setColor(0xFFD6EEF8); cv.drawPath(fold,p);
        }
        private void xLogo(Canvas cv,RectF r,float s){
            p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000);
            cv.drawRoundRect(r,s*0.22f,s*0.22f,p);
            p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s*0.11f); p.setStrokeCap(Paint.Cap.BUTT);
            float cx=r.centerX(),cy=r.centerY(),d=s*0.24f;
            cv.drawLine(cx-d,cy-d,cx+d,cy+d,p);
            cv.drawLine(cx+d,cy-d,cx-d,cy+d,p);
            // thin counter-stroke gives the X its cut look
            p.setColor(0xFF000000); p.setStrokeWidth(s*0.035f);
            cv.drawLine(cx+d*0.55f,cy-d,cx-d*0.55f,cy+d,p);
            p.setStyle(Paint.Style.FILL);
        }
        private void youtube(Canvas cv,RectF r,float s){
            grad(r,0xFFFF4E45,0xFFD60000);
            RectF rr=new RectF(r.left,r.top+s*0.14f,r.right,r.bottom-s*0.14f);
            cv.drawRoundRect(rr,s*0.20f,s*0.20f,p); p.setShader(null);
            Path tri=new Path();
            float cx=r.centerX(),cy=r.centerY();
            tri.moveTo(cx-s*0.13f,cy-s*0.18f);
            tri.lineTo(cx+s*0.20f,cy);
            tri.lineTo(cx-s*0.13f,cy+s*0.18f);
            tri.close();
            p.setColor(Color.WHITE); cv.drawPath(tri,p);
        }
        private void facebook(Canvas cv,RectF r,float s){
            grad(r,0xFF2D88FF,0xFF1450C8);
            cv.drawCircle(r.centerX(),r.centerY(),s/2f,p); p.setShader(null);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD));
            p.setTextSize(s*0.78f); p.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm=p.getFontMetrics();
            cv.drawText("f",r.centerX()+s*0.06f,
                r.centerY()-(fm.ascent+fm.descent)/2f+s*0.10f,p);
        }
        private void instagram(Canvas cv,RectF r,float s){
            p.setShader(new LinearGradient(r.left,r.bottom,r.right,r.top,
                new int[]{0xFFFEDA75,0xFFFA7E1E,0xFFD62976,0xFF962FBF,0xFF4F5BD5},
                null,Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            cv.drawRoundRect(r,s*0.26f,s*0.26f,p); p.setShader(null);
            p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s*0.065f);
            RectF inner=new RectF(r.left+s*0.20f,r.top+s*0.20f,
                r.right-s*0.20f,r.bottom-s*0.20f);
            cv.drawRoundRect(inner,s*0.16f,s*0.16f,p);
            cv.drawCircle(r.centerX(),r.centerY(),s*0.155f,p);
            p.setStyle(Paint.Style.FILL);
            cv.drawCircle(r.right-s*0.30f,r.top+s*0.30f,s*0.045f,p);
        }
        private void tiktok(Canvas cv,RectF r,float s){
            p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0xFF0A0A0F);
            cv.drawRoundRect(r,s*0.22f,s*0.22f,p);
            note(cv,r,s,-s*0.035f,-s*0.02f,0xFF25F4EE);
            note(cv,r,s, s*0.035f, s*0.02f,0xFFFE2C55);
            note(cv,r,s,0,0,Color.WHITE);
        }
        private void note(Canvas cv,RectF r,float s,float dx,float dy,int color){
            float cx=r.centerX()+dx,cy=r.centerY()+dy;
            p.setColor(color); p.setStyle(Paint.Style.FILL);
            // note head
            cv.save(); cv.rotate(-18,cx-s*0.10f,cy+s*0.20f);
            cv.drawOval(new RectF(cx-s*0.24f,cy+s*0.10f,cx+s*0.04f,cy+s*0.30f),p);
            cv.restore();
            // stem
            cv.drawRect(cx-s*0.015f,cy-s*0.28f,cx+s*0.055f,cy+s*0.22f,p);
            // flag curve
            Path flag=new Path();
            flag.moveTo(cx+s*0.055f,cy-s*0.28f);
            flag.quadTo(cx+s*0.30f,cy-s*0.22f,cx+s*0.28f,cy+s*0.02f);
            flag.quadTo(cx+s*0.18f,cy-s*0.10f,cx+s*0.055f,cy-s*0.10f);
            flag.close(); cv.drawPath(flag,p);
        }
        private void other(Canvas cv,RectF r,float s){
            grad(r,0xFF0E7A4A,0xFF04231A);
            cv.drawCircle(r.centerX(),r.centerY(),s/2f,p); p.setShader(null);
            // gold rising bars
            p.setColor(0xFFE8C766);
            float base=r.bottom-s*0.26f,bw=s*0.11f,gap=s*0.06f;
            float startX=r.centerX()-(bw*3+gap*2)/2f;
            float[] hs={0.18f,0.30f,0.44f};
            for(int i=0;i<3;i++){
                float l=startX+i*(bw+gap);
                cv.drawRoundRect(new RectF(l,base-s*hs[i],l+bw,base),
                    s*0.03f,s*0.03f,p);
            }
        }
    }

    /** Line chart with gradient fill. Points: [epochMillis, count]. */
    public static class Chart extends View{
        public List<long[]> points=new ArrayList<>();
        public List<long[]> points2=new ArrayList<>();
        public int lineColor2=0xFFE8C766;
        public String touchLabel="";
        public int lineColor=0xFF2FBF71, textColor=0xFFC9BFA3,
                   gridColor=0x33FFFFFF;
        public String firstLabel="",lastLabel="",emptyText="";
        public java.util.function.Function<Long,String> fmt=v->String.valueOf(v);
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        public Chart(Context c){ super(c); }
        public void setData(List<long[]> pts){ points=pts; invalidate(); }
        @Override protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight();
            if(points==null||points.size()<2){
                p.setColor(textColor); p.setTextSize(dp(13));
                p.setTextAlign(Paint.Align.CENTER);
                cv.drawText(emptyText,w/2f,h/2f,p);
                if(points!=null&&points.size()==1){
                    p.setColor(lineColor); p.setStyle(Paint.Style.FILL);
                    cv.drawCircle(w/2f,h/2f-dp(22),dp(5),p);
                }
                return;
            }
            long min=Long.MAX_VALUE,max=Long.MIN_VALUE;
            long t0=points.get(0)[0],t1=points.get(points.size()-1)[0];
            for(long[] pt:points){ min=Math.min(min,pt[1]); max=Math.max(max,pt[1]); }
            if(points2!=null) for(long[] pt:points2){
                min=Math.min(min,pt[1]); max=Math.max(max,pt[1]);
                t0=Math.min(t0,pt[0]); t1=Math.max(t1,pt[0]);
            }
            long realMin=min,realMax=max;
            if(max==min){ max=min+1; }
            long pad=Math.max(1,(max-min)/8); max+=pad; min=Math.max(0,min-pad);
            float left=dp(8),right=w-dp(8),top=dp(22),bottom=h-dp(24);
            // grid
            p.setColor(gridColor); p.setStrokeWidth(1f); p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<=3;i++){
                float y=top+(bottom-top)*i/3f;
                cv.drawLine(left,y,right,y,p);
            }
            Path line=new Path(),fill=new Path();
            float spanT=Math.max(1,t1-t0);
            for(int i=0;i<points.size();i++){
                long[] pt=points.get(i);
                float x=left+(right-left)*(pt[0]-t0)/spanT;
                float y=bottom-(bottom-top)*(pt[1]-min)/(float)(max-min);
                if(i==0){ line.moveTo(x,y); fill.moveTo(x,bottom); fill.lineTo(x,y); }
                else{ line.lineTo(x,y); fill.lineTo(x,y); }
                if(i==points.size()-1) fill.lineTo(x,bottom);
            }
            fill.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,top,0,bottom,
                (lineColor&0x00FFFFFF)|0x55000000,
                (lineColor&0x00FFFFFF)|0x05000000,Shader.TileMode.CLAMP));
            cv.drawPath(fill,p); p.setShader(null);
            p.setStyle(Paint.Style.STROKE); p.setColor(lineColor);
            p.setStrokeWidth(dp(2.5f)); p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            cv.drawPath(line,p);
            if(points2!=null&&points2.size()>=2){
                Path line2=new Path();
                for(int i=0;i<points2.size();i++){
                    long[] pt=points2.get(i);
                    float x=left+(right-left)*(pt[0]-t0)/spanT;
                    float y=bottom-(bottom-top)*(pt[1]-min)/(float)(max-min);
                    if(i==0) line2.moveTo(x,y); else line2.lineTo(x,y);
                }
                p.setColor(lineColor2); cv.drawPath(line2,p);
            }
            // dots (skip middle dots when dense)
            p.setStyle(Paint.Style.FILL);
            int step=points.size()>40?points.size()/20:1;
            for(int i=0;i<points.size();i+=step){
                long[] pt=points.get(i);
                float x=left+(right-left)*(pt[0]-t0)/spanT;
                float y=bottom-(bottom-top)*(pt[1]-min)/(float)(max-min);
                p.setColor(lineColor); cv.drawCircle(x,y,dp(3.5f),p);
                p.setColor(Color.WHITE); cv.drawCircle(x,y,dp(1.6f),p);
            }
            long[] lp=points.get(points.size()-1);
            float lx=left+(right-left)*(lp[0]-t0)/spanT;
            float ly=bottom-(bottom-top)*(lp[1]-min)/(float)(max-min);
            p.setColor(lineColor); cv.drawCircle(lx,ly,dp(5),p);
            p.setColor(Color.WHITE); cv.drawCircle(lx,ly,dp(2.2f),p);
            // labels
            p.setColor(textColor); p.setTextSize(dp(11));
            p.setTextAlign(Paint.Align.LEFT);
            cv.drawText(fmt.apply(realMax),left,dp(14),p);
            p.setTextAlign(Paint.Align.RIGHT);
            cv.drawText(fmt.apply(realMin),right,dp(14),p);
            if(!touchLabel.isEmpty()){
                p.setTextAlign(Paint.Align.CENTER);
                p.setColor(lineColor);
                cv.drawText(touchLabel,w/2f,dp(14),p);
            }
            p.setTextAlign(Paint.Align.LEFT);
            cv.drawText(firstLabel,left,h-dp(6),p);
            p.setTextAlign(Paint.Align.RIGHT);
            cv.drawText(lastLabel,right,h-dp(6),p);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent ev){
            if(points==null||points.size()<2) return false;
            if(ev.getAction()==android.view.MotionEvent.ACTION_DOWN
                    ||ev.getAction()==android.view.MotionEvent.ACTION_MOVE){
                float left=dp(8),right=getWidth()-dp(8);
                long t0=points.get(0)[0],
                     t1=points.get(points.size()-1)[0];
                float frac=Math.max(0,Math.min(1,
                    (ev.getX()-left)/Math.max(1,right-left)));
                long target=t0+(long)((t1-t0)*frac);
                long[] best=points.get(0);
                for(long[] pt:points)
                    if(Math.abs(pt[0]-target)<Math.abs(best[0]-target))
                        best=pt;
                java.text.SimpleDateFormat df=new java.text.SimpleDateFormat(
                    "d MMM yyyy",java.util.Locale.ENGLISH);
                touchLabel=df.format(new java.util.Date(best[0]))
                    +" • "+fmt.apply(best[1]);
                setContentDescription(touchLabel);
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            }
            if(ev.getAction()==android.view.MotionEvent.ACTION_UP
                    ||ev.getAction()==android.view.MotionEvent.ACTION_CANCEL){
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return super.onTouchEvent(ev);
        }
        private float dp(float v){
            return v*getResources().getDisplayMetrics().density;
        }
    }
}
