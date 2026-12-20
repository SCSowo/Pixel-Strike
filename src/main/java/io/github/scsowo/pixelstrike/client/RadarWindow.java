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
