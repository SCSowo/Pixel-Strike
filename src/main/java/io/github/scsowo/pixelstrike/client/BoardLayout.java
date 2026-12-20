package io.github.scsowo.pixelstrike.client;

/** Calculate both panels in GUI units so their physical size follows the viewport. */
record BoardLayout(int left,int top,float scale,int sidebar,int reportY) {
    static BoardLayout fit(int width,int height,int tableHeight,boolean review,boolean report) {
        int radar=Math.min(130,Math.min(height/3,width/4));
        int sidebar=review?4:Math.max(radar+14,report?Math.round(width*.28f):0);
        float scale=Math.min(Math.min(width*.67f/484,height*.76f/tableHeight),(width-sidebar-6)/484f);
        if(tableHeight<200) scale=Math.min(scale,height/300f);
        int left=Math.max(sidebar,Math.round((width-484*scale)/2));
        return new BoardLayout(left,Math.round((height-tableHeight*scale)/2),scale,sidebar,radar+31);
    }
}
