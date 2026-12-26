package io.github.scsowo.pixelstrike.client;

import java.util.HashSet;

public class DisplayTest {
    public static void main(String[] args) {
        for(int[] size:new int[][]{{320,240},{640,480},{1280,720},{1920,1080},{2560,1361},{3440,1440},{3840,2160}}) {
            for(int factor=1;factor<=9;factor++) {
                int width=(size[0]+factor-1)/factor,height=(size[1]+factor-1)/factor;
                if(width<320 || height<240) continue;
                float scale=BoardLayout.playerScale(width,height);
                int sizeRadar=Math.min(130,Math.min(height/3,width/4));
                int radarY=BoardLayout.playerRadarY(width,height,sizeRadar);
                assert radarY>46*scale+2 || sizeRadar+10+BoardLayout.HEADER_HALF*scale<=width/2;
                assert radarY+sizeRadar<height-60;
                int pausedY=BoardLayout.playerRadarY(width,height,sizeRadar,true);
                assert pausedY>61*scale+2 || sizeRadar+10+BoardLayout.HEADER_HALF*scale<=width/2;
                assert pausedY+sizeRadar<height-60;
                for(int slots=1;slots<=10;slots++) {
                    var tv=BoardLayout.broadcast(width,height,slots);
                    assert tv.scale()>0 && tv.top()*tv.scale()>tv.radarY()+tv.radarSize()+2;
                    assert (tv.top()+slots*BoardLayout.CARD_STEP)*tv.scale()<=height-(slots>5?32:14);
                    assert tv.radarSize()>0 && tv.radarSize()+10+BoardLayout.HEADER_HALF*tv.scale()<=width/2;
                    int scaled=(int)(width/tv.scale());
                    assert scaled/2-BoardLayout.TARGET_HALF>=BoardLayout.CARD_WIDTH+8;
                    int name=tv.feedNameWidth(scaled);
                    assert name>=32 && 2*name+54+BoardLayout.HEADER_HALF<=scaled/2;
                    assert tv.top()>=47;
                }
                for(int h:new int[]{123,133,290,300,360,415}) {
                    var layout=BoardLayout.fit(width,height,h,false,true);
                    assert layout.left()>=layout.sidebar() && layout.top()>0;
                    assert layout.left()+484*layout.scale()<=width;
                    assert layout.top()+h*layout.scale()<=height;
                    assert layout.reportY()+6<height && layout.scale()>0;
                }
            }
        }
        var local=RadarWindow.view(100,-80,256,130,false,177.25,22.75);
        assert local.span()==72 && local.x(177.25)==65 && local.y(22.75)==65;
        assert local.x(181.25)-local.x(177.25)==7;
        assert local.edge(265,165,65,65,5).equals(new RadarWindow.Icon(125,95));
        assert local.edge(-40,65,65,65,5).equals(new RadarWindow.Icon(5,65));
        assert local.edge(25,25,65,65,5).equals(new RadarWindow.Icon(25,25));
        var edge=RadarWindow.view(100,-80,256,130,false,102,174);
        assert edge.west()==100 && edge.north()==104 && edge.y(176)==130;
        var full=RadarWindow.view(100,-80,256,400,true,177.25,22.75);
        assert full.span()==256 && full.x(100)==0 && full.y(176)==400;
        var small=RadarWindow.view(-16,-16,32,128,false,0,0);
        assert small.span()==32 && small.x(0)==64;
        for(int pixels:new int[]{80,130,168}) {
            var radar=RadarWindow.view(0,0,72,pixels,true,0,0);
            for(int p:new int[]{0,pixels/2,pixels}) {
                var labels=new java.util.ArrayList<RadarWindow.Icon>();
                for(int i=0;i<4;i++) {
                    var label=radar.label(p,p,labels);
                    assert label.x()>=9 && label.x()<=pixels-9;
                    assert label.y()>=7 && label.y()<=pixels-7;
                    for(int j=0;j<i;j++) assert Math.abs(labels.get(j).y()-label.y())>=14;
                }
            }
        }
        // Planting at the camera position must leave room for both the arrow and the C4.
        for(boolean large:new boolean[]{false,true}) {
            for(int pixels:new int[]{80,104,130}) {
                var radar=RadarWindow.view(0,0,256,pixels,large,128,128);
                int x=radar.x(128),y=radar.y(128);
                // The same 12-block gap is clear locally but overlaps on the full map.
                int east=radar.x(140);
                var projected=radar.plantedIcon(east,y,x,y);
                assert projected.x()==east && (projected.y()!=y)==large;
                var same=radar.plantedIcon(x,y,x,y);
                assert same.x()==x && same.y()<=y-12;
                var near=radar.plantedIcon(x+3,y+2,x,y);
                assert near.x()==x+3 && near.y()>=y+12;
                assert radar.plantedIcon(x+12,y,x,y).equals(new RadarWindow.Icon(x+12,y));
                assert radar.plantedIcon(x,y-12,x,y).equals(new RadarWindow.Icon(x,y-12));
                for(int corner:new int[]{0,pixels-1}) {
                    var icon=radar.plantedIcon(corner,corner,corner,corner);
                    assert icon.x()>=5 && icon.x()+5<=pixels;
                    assert icon.y()>=5 && icon.y()+5<=pixels;
                    assert Math.abs(icon.y()-corner)>=12;
                }
                // A point outside the local map must not be pulled into view.
                assert radar.plantedIcon(2,-7,2,1).equals(new RadarWindow.Icon(2,-7));
            }
        }
        var unique=new HashSet<String>();
        for(int i=0;i<=40;i++) {
            String s=Integer.toString(i);
            StringBuilder pixels=new StringBuilder();
            int[] ink=new int[s.length()];
            for(int y=0;y<9;y++) for(int x=0;x<TimerFace.width(s);x++) {
                boolean lit=TimerFace.lit(s,x,y);
                if(lit) {
                    assert x%6!=0 && y>0 && y<8;
                    ink[(x-1)/6]++;
                }
                pixels.append(lit?'#':'.');
            }
            for(int n:ink) assert n>=8;
            assert unique.add(pixels.toString());
            if(i==32) System.out.println(pixels.toString().replaceAll("(.{13})","$1\n"));
        }
        System.out.println("Display tests passed");
    }
}
