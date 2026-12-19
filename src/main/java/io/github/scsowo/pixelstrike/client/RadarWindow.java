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
}
