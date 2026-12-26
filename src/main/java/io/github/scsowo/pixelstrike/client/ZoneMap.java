package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import java.util.List;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** North-up editing view. Sample loaded terrain at the current floor when opening the page. */
final class ZoneMap {
    static final int LEFT=242,TOP=50,WIDTH=296,HEIGHT=208;
    private static final int TILE=4;
    private static final String[] LABELS={"T","CT","A","B"};
    private final int[][] terrain=new int[HEIGHT/TILE][WIDTH/TILE];
    private double scale,cx,cz;
    private BlockPos here;
    private CompoundTag snapshot;

    static int color(int i) {
        return switch(i) {case 0->T;case 1->CT;case 2,3->0xffffce80;default->ACCENT;};
    }
    static String dims(int[] q) {
        return (q[1]-q[0]+1)+" × "+(q[3]-q[2]+1)+" × "+(q[5]-q[4]+1);
    }
    private int u(double x) {return (int)Math.round(LEFT+WIDTH*.5+(x-cx)*scale);}
    private int v(double z) {return (int)Math.round(TOP+HEIGHT*.5+(z-cz)*scale);}

    private void sample(Minecraft mc,CompoundTag n,BlockPos feet,List<SpawnMarkers.Marker> markers) {
        snapshot=n.copy();
        here=feet;
        var first=n.contains("corner")?BlockPos.of(n.getLong("corner")):feet;
        int[] area=Arena.zone(first,feet);
        for(var id:Arena.KEYS) {
            var zone=n.getIntArray(id);
            if(zone.length!=6) continue;
            area[0]=Math.min(area[0],zone[0]);area[1]=Math.max(area[1],zone[1]);
            area[4]=Math.min(area[4],zone[4]);area[5]=Math.max(area[5],zone[5]);
        }
        for(var m:markers) {
            var p=BlockPos.containing(m.feet());
            area[0]=Math.min(area[0],p.getX());area[1]=Math.max(area[1],p.getX());
            area[4]=Math.min(area[4],p.getZ());area[5]=Math.max(area[5],p.getZ());
        }
        cx=(area[0]+area[1]+1)*.5;
        cz=(area[4]+area[5]+1)*.5;
        scale=Math.min(8,Math.min((WIDTH-32.0)/(area[1]-area[0]+1),(HEIGHT-44.0)/(area[5]-area[4]+1)));
        var pos=new BlockPos.MutableBlockPos();
        for(int row=0;row<terrain.length;row++) for(int col=0;col<terrain[row].length;col++) {
            double x=cx+((col+.5)*TILE-WIDTH*.5)/scale,z=cz+((row+.5)*TILE-HEIGHT*.5)/scale;
            terrain[row][col]=0xff0e1726;
            pos.set(x,here.getY(),z);
            if(!mc.level.hasChunkAt(pos)) continue;
            for(int dy=2;dy>=-4;dy--) {
                pos.setY(here.getY()+dy);
                var state=mc.level.getBlockState(pos);
                if(state.isAir()) continue;
                int tint=state.getMapColor(mc.level,pos).col;
                int light=dy>=0?3:1;
                terrain[row][col]=0xff111b29+((tint&0xf8f8f8)>>3)*light;
                break;
            }
        }
    }

    private boolean changed(CompoundTag n,BlockPos feet) {
        if(!feet.equals(here) || snapshot==null || snapshot.getLong("corner")!=n.getLong("corner")
                || snapshot.contains("corner")!=n.contains("corner")) return true;
        for(var key:Arena.KEYS) if(!java.util.Arrays.equals(snapshot.getIntArray(key),n.getIntArray(key))) return true;
        return false;
    }
    void invalidate() {snapshot=null;}

    void draw(GuiGraphics g,CompoundTag n,int selected,boolean quick,List<SpawnMarkers.Marker> markers) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null) return;
        var feet=mc.player.blockPosition();
        if(changed(n,feet)) sample(mc,n,feet,markers);
        for(int row=0;row<terrain.length;row++) {
            var pixels=terrain[row];
            int y=TOP+row*TILE;
            for(int start=0,end;start<pixels.length;start=end) {
                end=start+1;
                while(end<pixels.length && pixels[end]==pixels[start]) end++;
                g.fill(LEFT+start*TILE,y,LEFT+end*TILE,y+TILE,pixels[start]);
            }
        }
        for(int i=LEFT+12;i<LEFT+WIDTH;i+=24) g.fill(i,TOP,i+1,TOP+HEIGHT,0x12ffffff);
        for(int i=TOP+8;i<TOP+HEIGHT;i+=24) g.fill(LEFT,i,LEFT+WIDTH,i+1,0x12ffffff);
        boolean pending=selected>=0 && n.contains("corner");
        for(int i=4;i>=0;i--) {
            if(i==selected && (pending || quick)) continue;
            int[] q=n.getIntArray(Arena.KEYS[i]);
            if(q.length!=6) continue;
            boolean spawn=i<2 && !markers.isEmpty();
            rect(g,q,color(i),selected==i,i<4 && !spawn?LABELS[i]:"");
            if(spawn) badge(g,(u(q[0])+u(q[1]+1))/2,v(q[4])-10,color(i),LABELS[i]);
        }
        for(var marker:markers) {
            int x=u(marker.feet().x),z=v(marker.feet().z);
            var dir=marker.facing();
            for(int k=1;k<=8;k++) {
                int wing=k>=6?8-k:0;
                for(int side=-wing;side<=wing;side++) {
                    int dx=x+(int)Math.round(k*dir.x-side*dir.z),dz=z+(int)Math.round(k*dir.z+side*dir.x);
                    g.fill(dx,dz,dx+1,dz+1,marker.color());
                }
            }
            g.fill(x-1,z-1,x+2,z+2,marker.color());
        }
        int ink=selected<0?WHITE:color(selected);
        if(pending || quick) {
            var start=pending?BlockPos.of(n.getLong("corner")):feet.offset(-3,-1,-3);
            var end=pending?feet:feet.offset(3,3,3);
            int[] q=Arena.zone(start,end);
            if(!Arena.valid(q,selected==4)) ink=0xffff5757;
            rect(g,q,ink,true,"");
            boolean east=start.getX()<=end.getX(),south=start.getZ()<=end.getZ();
            corner(g,u(east?q[0]:q[1]+1),v(south?q[4]:q[5]+1),east?-1:1,ink,"1");
            if(!start.equals(end)) corner(g,u(east?q[1]+1:q[0]),v(south?q[5]+1:q[4]),east?1:-1,WHITE,"2");
            if(quick) {
                String dims=dims(q);
                g.fill(LEFT+5,TOP+HEIGHT-18,LEFT+15+mc.font.width(dims),TOP+HEIGHT-4,0xdd0b1421);
                g.drawString(mc.font,dims,LEFT+10,TOP+HEIGHT-15,ink,false);
            }
        }
        if(!pending) {
            int x=u(feet.getX()+.5),z=v(feet.getZ()+.5);
            g.fill(x-6,z,x+7,z+1,WHITE);
            g.fill(x,z-6,x+1,z+7,WHITE);
            g.renderOutline(x-3,z-3,7,7,ink);
            if(selected>=0 && !quick && !n.contains(Arena.KEYS[selected])) {
                badge(g,x,z-14,ink,"1");
                if(java.util.Arrays.stream(Arena.KEYS).noneMatch(n::contains)) example(g,x,z,ink);
            }
        }
    }

    // Only a blank slot gets a dotted example. Solid outlines always correspond to real coordinates.
    private static void example(GuiGraphics g,int x,int y,int ink) {
        int faint=0x77000000|(ink&0xffffff);
        for(int i=0;i<60;i+=6) {
            g.fill(x+i,y,x+i+3,y+1,faint);
            g.fill(x+i,y+36,x+i+3,y+37,faint);
        }
        for(int i=0;i<36;i+=6) {
            g.fill(x,y+i,x+1,y+i+3,faint);
            g.fill(x+60,y+i,x+61,y+i+3,faint);
        }
        int step=(int)(net.minecraft.Util.getMillis()/160%12);
        for(int i=1;i<10;i++) {
            int dx=x+6*i,dy=y+36*i/10;
            g.fill(dx-1,dy-1,dx+1,dy+1,i==step?WHITE:faint);
        }
        g.renderOutline(x+57,y+33,7,7,ink);
        badge(g,x+60,y+50,ink,"2");
    }

    void highlight(GuiGraphics g,net.minecraft.world.phys.Vec3 feet) {
        g.renderOutline(u(feet.x)-3,v(feet.z)-3,7,7,WHITE);
    }

    private static void corner(GuiGraphics g,int x,int z,int side,int ink,String label) {
        g.fill(x-2,z-2,x+3,z+3,ink);
        badge(g,x+side*10,z,ink,label);
    }

    private void rect(GuiGraphics g,int[] q,int ink,boolean focus,String name) {
        int x=u(q[0]),z=v(q[4]),w=Math.max(2,u(q[1]+1)-x),h=Math.max(2,v(q[5]+1)-z);
        g.fill(x,z,x+w,z+h,(ink&0xffffff)|(focus?0x45000000:0x16000000));
        g.renderOutline(x,z,w,h,ink);
        if(focus && !name.isEmpty()) {
            g.fill(x-2,z-2,x+3,z+3,ink);
            g.fill(x+w-3,z+h-3,x+w+2,z+h+2,ink);
        }
        if(!name.isEmpty()) badge(g,x+w/2,z+h/2,ink,name);
    }
    private static void badge(GuiGraphics g,int x,int y,int color,String name) {
        var font=Minecraft.getInstance().font;
        int r=font.width(name)/2+3;
        g.fill(x-r,y-6,x+r,y+6,0xef0c1420);
        g.drawCenteredString(font,name,x,y-4,color);
    }
}
