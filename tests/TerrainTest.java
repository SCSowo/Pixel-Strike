package io.github.scsowo.pixelstrike.demo;

import java.nio.file.*;
import java.io.*;
import java.util.*;

public class TerrainTest {
    static byte[] terrain;
    static boolean solid(int x,int y,int z) {
        return x<192 || x>=352 || y< -64 || y>=0 || z< -48 || z>=112 ||
                terrain[((y+64)*160+z+48)*160+x-192]!=0;
    }
    public static void main(String[] args) throws Exception {
        terrain=Files.readAllBytes(Path.of("build/terrain.bin"));
        try(PrintWriter out=new PrintWriter("build/"+args[0]+".csv")){
            out.println("site,r,x,y,z,hp");
            for(int centerZ:new int[]{38,34,18}) for(int r:new int[]{36,40,44,48}) {
                if(solid(272,-55,centerZ))throw new AssertionError();
                WaveField wave=new WaveField(r,40);
                wave.advance(Integer.MAX_VALUE,(x,y,z)->solid(x+272,y-55,z+centerZ));
                int total=0,kills=0,hit=0;
                for(int z=centerZ-36;z<=centerZ+36;z++)for(int x=236;x<=308;x++)
                    for(int y=-61;y<=-43;y++){
                        if(!solid(x,y-1,z)||solid(x,y,z)||solid(x,y+1,z))continue;
                        int loss=(int)wave.loss(x-272,y+55,z-centerZ,20);
                        if (centerZ==38 && r==40 && x==296 && y==-54 && z==22)
                            System.out.println("F2 sample loss: "+loss);
                        out.println(centerZ+","+r+","+x+","+y+","+z+","+(20-loss));
                        if(y<=-53 && Math.hypot(x-272,z-centerZ)<=30){
                            total++;
                            if(loss==20)kills++;
                            if(loss>0)hit++;
                        }
                    }
                System.out.printf("z=%d r=%d %d/%d lethal %d hit%n",centerZ,r,kills,total,hit);
            }
        }
    }
}
