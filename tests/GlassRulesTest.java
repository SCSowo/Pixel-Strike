package io.github.scsowo.pixelstrike.demo;

import java.nio.file.*;
import java.util.*;

public class GlassRulesTest {
    static boolean facade(byte[] terrain,int index) {
        return terrain[index]==3 && GlassRules.facade(
                terrain[index+320*256]==3 || terrain[index-320*256]==3,
                terrain[index+1]==3 || terrain[index-1]==3,
                terrain[index+256]==3 || terrain[index-256]==3);
    }
    public static void main(String[] args) throws Exception {
        assert GlassRules.inCore(25,5,false);
        assert !GlassRules.inCore(26,5,false);
        assert !GlassRules.inCore(1,5,true);
        assert GlassRules.total(20,12,2)==14;
        assert GlassRules.total(20,0,200)==4;
        assert GlassRules.total(2,0,4)==1;
        assert GlassRules.total(1,0,4)==0;
        assert GlassRules.total(0.5f,0,4)==0;
        assert GlassRules.total(20,19.5f,4)==19.5f;
        assert GlassRules.total(20,20,4)==20;
        assert GlassRules.hit(1)==2 && GlassRules.hit(5)==1 && GlassRules.hit(7)==0;
        assert GlassRules.breaks(true,false,false,32);
        assert !GlassRules.breaks(true,false,true,1);
        assert !GlassRules.breaks(true,false,false,33);
        assert !GlassRules.breaks(false,false,false,1);
        assert GlassRules.breaks(false,true,false,8);
        assert !GlassRules.breaks(false,true,false,9);
        assert GlassRules.facade(true,true,false);
        assert GlassRules.facade(true,false,true);
        assert !GlassRules.facade(false,true,true);
        assert !GlassRules.facade(true,true,true);
        int ticks = GlassRules.duration(220);
        assert ticks == 147;
        for (int d=1;d<=220;d++) {
            int at=GlassRules.arrival(d,220,ticks);
            assert at>=GlassRules.arrival(d-1,220,ticks);
            assert 220.0*at/ticks>=d-1e-6;
            assert 220.0*(at-1)/ticks<d;
        }
        System.out.println("GlassRules tests passed");
        if (args.length==0) return;
        byte[] terrain=Files.readAllBytes(Path.of(args[0]));
        for(int[] site:new int[][]{{177,-60,22},{272,-55,38},{216,-53,66},{202,-60,20},{200,-60,17}}) {
            int[] counts=new int[6];
            WaveField field=new WaveField(40,40);
            field.advance(Integer.MAX_VALUE,(i,j,k)->{
                int x=site[0]+i-96,y=site[1]+j+64,z=site[2]+k+80;
                if(y<0||y>=64)return true;
                int index=(y*320+z)*256+x;
                byte block=terrain[index];
                if(block>=2){
                    counts[0]++;
                    if(GlassRules.inCore(i*i+j*j+k*k,5,false) || GlassRules.breaks(block==2 || facade(terrain,index),false,false,field.frontierDistance()+1)){
                        counts[1]++;
                        if(block!=2)counts[2]++;
                        if(block==3 && i*i+j*j+k*k<=25)counts[3]++;
                        if(x+96>=192 && x+96<=205 && z-80==30 && y-64>=-52 && y-64<=-43) {
                            counts[4]++;
                            if(y-64==-43)counts[5]++;
                        }
                    }
                }
                return block!=0;
            });

            if(site[0]==272)assert counts[3]==21;
            if(site[0]==202 || site[0]==200) {
                assert counts[4]==140 : Arrays.toString(counts);
                assert counts[5]==14 : Arrays.toString(counts);
            }
            System.out.println(Arrays.toString(site)+" reached/shatter/fullBroken/core/wall/top="+Arrays.toString(counts));
        }
    }
}
