package io.github.scsowo.pixelstrike.client;

/** North-up map projection shared by the floor, areas and markers. */
record RadarWindow(double west,double north,int span,int pixels) {
    static RadarWindow view(int left,int top,int size,int pixels,boolean large,double x,double z) {
        int span=large?size:Math.min(72,size);
        return new RadarWindow(Math.max(left,Math.min(left+size-span,x-span*.5)),
                Math.max(top,Math.min(top+size-span,z-span*.5)),span,pixels);
    }
    int x(double block) { return (int)Math.round((block-west)*pixels/span); }
    int y(double block) { return (int)Math.round((block-north)*pixels/span); }

    record Icon(int x,int y) {}

    Icon edge(int x,int y,int selfX,int selfY,int pad) {
        int hi=pixels-pad;
        double sx=Math.max(pad,Math.min(hi,selfX)),sy=Math.max(pad,Math.min(hi,selfY));
        double dx=x-sx,dy=y-sy;
        double t=1;
        if(dx!=0) t=Math.min(t,((dx>0?hi:pad)-sx)/dx);
        if(dy!=0) t=Math.min(t,((dy>0?hi:pad)-sy)/dy);
        return new Icon((int)Math.round(sx+t*dx),(int)Math.round(sy+t*dy));
    }

    // Stacked floors can put two different site names at the same projected point.
    Icon label(int x,int y,java.util.List<Icon> placed) {
        x=Math.max(9,Math.min(pixels-9,x));
        y=Math.max(7,Math.min(pixels-7,y));
        int best=y,distance=Integer.MAX_VALUE;
        for(int row=7;row<=pixels-7;row++) {
            if(Math.abs(row-y)>=distance) continue;
            boolean clear=true;
            for(int i=0;i<placed.size();i++) {
                Icon other=placed.get(i);
                if(Math.abs(x-other.x)<18 && Math.abs(row-other.y)<14) {clear=false;break;}
            }
            if(clear) {best=row;distance=Math.abs(row-y);}
            if(distance==0) break;
        }
        var icon=new Icon(x,best);
        placed.add(icon);
        return icon;
    }

    // Local GUI pixels. Keep the icon on the same side of the arrow if space permits.
    Icon plantedIcon(int x,int y,int selfX,int selfY) {
        int radius=5,clearance=radius+7; // The rotating arrow reaches 7 pixels.
        if(x<0 || y<0 || x>=pixels || y>=pixels
                || Math.abs(x-selfX)>=clearance || Math.abs(y-selfY)>=clearance) return new Icon(x,y);
        int above=selfY-clearance-2,below=selfY+clearance+2;
        boolean up=above>=radius && (y<=selfY || below+radius>pixels);
        return new Icon(Math.max(radius,Math.min(pixels-radius,x)),up ? above : below);
    }
}
