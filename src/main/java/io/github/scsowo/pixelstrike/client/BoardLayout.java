package io.github.scsowo.pixelstrike.client;

/** Calculate both panels in GUI units so their physical size follows the viewport. */
record BoardLayout(int left,int top,float scale,int sidebar,int reportY) {
    record Broadcast(float scale,int top,int radarY,int radarSize) {
        int feedNameWidth(int scaledWidth) {
            return Math.min(105,(scaledWidth/2-HEADER_HALF-60)/2);
        }
    }
    static final int CARD_STEP=36, CARD_WIDTH=186, TARGET_HALF=86, HEADER_HALF=134;
    static float playerScale(int width,int height) {
        return Math.min(.85f,Math.min(width/560f,height/360f));
    }
    static int headerHeight(boolean paused) {return paused?61:46;}
    static int playerRadarY(int width,int height,int size) {
        return playerRadarY(width,height,size,false);
    }
    static int playerRadarY(int width,int height,int size,boolean paused) {
        float scale=playerScale(width,height);
        return size+13+HEADER_HALF*scale>width/2 ? (int)Math.ceil(headerHeight(paused)*scale)+6 : 23;
    }
    static Broadcast broadcast(int width,int height,int slots) {
        int radar=Math.min(130,Math.min(height/3,width/4));
        float scale=Math.min(1f,Math.min(width/560f,height/360f));
        radar=Math.min(radar,width/2-(int)Math.ceil(HEADER_HALF*scale)-13);
        if(slots<=5) {
            int top=(int)(height/scale)-5*CARD_STEP-26;
            return new Broadcast(scale,top,7,Math.min(radar,(int)(top*scale)-14));
        }
        // Keep the left cards below the radar and the right cards above the gun HUD.
        radar=Math.min(radar,height/4);
        int bottom=height-Math.min(46,height/7);
        scale=Math.min(scale,(bottom-radar-16f)/(slots*CARD_STEP));
        return new Broadcast(scale,(int)(bottom/scale)-slots*CARD_STEP,7,radar);
    }

    static BoardLayout fit(int width,int height,int tableHeight,boolean review,boolean report) {
        int radar=Math.min(130,Math.min(height/3,width/4));
        int sidebar=review?4:Math.max(radar+14,report?Math.round(width*.28f):0);
        float fraction=tableHeight>320?.90f:.76f;
        float scale=Math.min(Math.min(width*.67f/484,height*fraction/tableHeight),(width-sidebar-6)/484f);
        if(tableHeight<200) scale=Math.min(scale,height/300f);
        int left=Math.max(sidebar,Math.round((width-484*scale)/2));
        return new BoardLayout(left,Math.round((height-tableHeight*scale)/2),scale,sidebar,radar+31);
    }
}
