package io.github.scsowo.pixelstrike.client;

/** Preserve fractional GUI pixels by blending the last column into the track. */
final class HudBar {
    @FunctionalInterface interface Fill {
        void rect(int x,int y,int right,int bottom,int color);
    }
    private HudBar() {}

    static void fill(Fill out,int left,int top,int width,int height,float fraction,int color) {
        span(out,left,top,width,height,fraction,color,false);
    }

    static void centered(Fill out,int mid,int top,int half,int height,float fraction,int color) {
        span(out,mid,top,half,height,fraction,color,true);
    }

    private static void span(Fill out,int x,int y,int w,int h,float fraction,int ink,boolean symmetric) {
        if(!(fraction>0) || w<=0 || h<=0) return;
        float length=w*Math.min(1f,fraction);
        int whole=(int)length;
        if(whole>0) out.rect(symmetric?x-whole:x,y,x+whole,y+h,ink);
        int alpha=Math.round((ink>>>24)*(length-whole));
        if(alpha==0) return;
        int edge=(alpha<<24)|(ink&0xffffff);
        out.rect(x+whole,y,x+whole+1,y+h,edge);
        if(symmetric) out.rect(x-whole-1,y,x-whole,y+h,edge);
    }
}
