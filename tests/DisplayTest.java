package io.github.scsowo.pixelstrike.client;

import java.util.HashSet;

public class DisplayTest {
    public static void main(String[] args) {
        for(int[] size:new int[][]{{1280,720},{1920,1080},{2560,1361},{3440,1440},{3840,2160}}) {
            for(int factor=1;factor<=9;factor++) {
                int width=(size[0]+factor-1)/factor,height=(size[1]+factor-1)/factor;
                if(width<320 || height<240) continue;
                for(int h:new int[]{123,290}) {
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
        var edge=RadarWindow.view(100,-80,256,130,false,102,174);
        assert edge.west()==100 && edge.north()==104 && edge.y(176)==130;
        var full=RadarWindow.view(100,-80,256,400,true,177.25,22.75);
        assert full.span()==256 && full.x(100)==0 && full.y(176)==400;
        var small=RadarWindow.view(-16,-16,32,128,false,0,0);
        assert small.span()==32 && small.x(0)==64;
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
