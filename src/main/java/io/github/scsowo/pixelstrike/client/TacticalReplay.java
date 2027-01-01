package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RadarFloor;
import io.github.scsowo.pixelstrike.demo.RoundClock;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Session-only replay of received radar snapshots. Never request hidden positions. */
final class TacticalReplay extends Screen {
    private record Frame(int round,long tick,int[] points,String event) {}
    private static String latest="";
    private static long expiry;
    static void frag(CompoundTag tag) {
        latest=tag.getString("killer")+"  /  "+tag.getString("gun")+"  /  "+tag.getString("victim");
        expiry=Util.getMillis()+2600;
    }
    private static final class Track {
        private static final int LIMIT=14000;
        final List<Frame> frames=new ArrayList<>();
        final CompoundTag zones=new CompoundTag();
        final int x,z,size;
        int[] pixels;
        Track(CompoundTag map,int x,int z,int size) {
            this.x=x;this.z=z;this.size=size;
            for(String key:List.of("a","b","ct","t")) zones.putIntArray(key,map.getIntArray(key));
        }
        // A long match can fill the cache before overtime. Keep the same memory
        // limit and the original timestamps, including the first frame of every round.
        void append(Frame frame) {
            if(frames.size()>=LIMIT) {
                int keep=0;
                var seen=new HashSet<Integer>();
                for(int i=0;i<frames.size();i++) {
                    var current=frames.get(i);
                    if(seen.add(current.round) || (i&1)==0) frames.set(keep++,current);
                }
                frames.subList(keep,frames.size()).clear();
            }
            frames.add(frame);
        }
    }
    private static final LinkedHashMap<Long,Track> cache=new LinkedHashMap<>();
    private static int[] flying=new int[0];
    static void clear() {cache.clear();latest="";expiry=0;flying=new int[0];}
    static void utility(CompoundTag tag) {
        var list=tag.getList("throws",Tag.TAG_COMPOUND);
        flying=new int[Math.min(32,list.size())*3];
        for(int i=0;i<flying.length;i+=3) {
            var p=list.getCompound(i/3);
            flying[i]=(int)Math.round(8*p.getDouble("x"));
            flying[i+1]=(int)Math.round(8*p.getDouble("z"));
            flying[i+2]=3;
        }
    }
    static void capture(CompoundTag map,int x,int z,int size,long tick) {
        long id=map.getLong("matchId");
        int round=map.getInt("replayRound");
        if(id==0 || round<1 || round>RoundClock.MAX_ROUNDS || size<=0 || size>1024) return;
        var track=cache.computeIfAbsent(id,k->new Track(map,x,z,size));
        while(cache.size()>12) cache.remove(cache.keySet().iterator().next());
        var frames=track.frames;
        if(track.x!=x || track.z!=z || track.size!=size) return;
        if(!frames.isEmpty() && tick-frames.get(frames.size()-1).tick<4) return;
        var dots=map.getList("dots",Tag.TAG_INT_ARRAY);
        int[] extra=map.getBoolean("broadcast")?flying:new int[0];
        int[] points=new int[3*Math.min(64,dots.size())+extra.length];
        int n=0;
        for(int i=0;i<Math.min(64,dots.size());i++) {
            var point=dots.getIntArray(i);
            if(point.length<4) continue;
            points[n++]=point[1];points[n++]=point[2];
            points[n++]=point[3]<2 && map.getBoolean("attack")?1-point[3]:point[3];
        }
        System.arraycopy(extra,0,points,n,extra.length);
        track.append(new Frame(round,tick,points,Util.getMillis()<expiry?latest:""));
    }
    static void floor(CompoundTag map,RadarFloor floor,int size) {
        var track=cache.get(map.getLong("matchId"));
        if(track==null || track.size!=size) return;
        if(track.pixels==null) track.pixels=new int[size*size];
        for(int i=0;i<size*size;i++) track.pixels[i]=floor.color(i);
    }
    static boolean available(long id,ReviewPanel.Rounds range) {
        var t=cache.get(id);
        return t!=null && t.frames.stream().anyMatch(f->range.includes(f.round));
    }
    private final Track track;
    private final List<Frame> frames;
    private final Screen parent;
    private ResourceLocation image;
    private long last;
    private double time;
    private int index;
    private boolean paused;
    TacticalReplay(Screen parent,long id,ReviewPanel.Rounds range) {
        super(Component.translatable("pixelstrike.menu.review"));
        this.parent=parent;
        track=cache.get(id);
        frames=track.frames.stream().filter(f->range.includes(f.round)).toList();
    }
    @Override protected void init() {
        last=Util.getMillis();
        if(image!=null || track.pixels==null) return;
        int n=track.size;
        var texture=new DynamicTexture(n,n,true);
        for(int i=0;i<n*n;i++) texture.getPixels().setPixelRGBA(i%n,i/n,track.pixels[i]);
        texture.upload();
        image=minecraft.getTextureManager().register("pixelstrike_replay",texture);
    }
    @Override public void removed() {
        if(image!=null) minecraft.getTextureManager().release(image);
        image=null;
    }
    @Override public boolean isPauseScreen() {return false;}
    @Override public void onClose() {minecraft.setScreen(parent);}
    private int size() {return Math.min(width-32,height-62);}
    private long duration() {return Math.max(1,frames.get(frames.size()-1).tick-frames.get(0).tick);}
    private void seek(double x) {
        time=Math.max(0,Math.min(1,(x-(width-size())/2)/size()))*duration();
        last=Util.getMillis();
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button!=0) return false;
        if(y>=height-32) seek(x);
        else if(time>=duration()) {time=0;paused=false;}
        else paused=!paused;
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if(b!=0 || y<height-36) return false;
        seek(x);return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==32) return mouseClicked(0,0,0);
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        long now=Util.getMillis();
        if(!paused) time=Math.min(duration(),time+(now-last)/50.0);
        last=now;
        double tick=frames.get(0).tick+time;
        while(index>0 && frames.get(index).tick>tick) index--;
        while(index+1<frames.size() && frames.get(index+1).tick<=tick) index++;
        var frame=frames.get(index);
        int w=size(),x=(width-w)/2,y=24,n=track.size;
        g.fill(x-3,y-3,x+w+3,y+w+3,0xff101923);
        if(image!=null) g.blit(image,x,y,w,w,0f,0f,n,n,n,n);
        var view=new RadarWindow(track.x,track.z,n,w);
        g.enableScissor(x,y,x+w,y+w);
        RadarView.drawZones(g,track.zones,view,x,y,true,0,0);
        for(int i=0;i<frame.points.length;i+=3) {
            int u=x+view.x(frame.points[i]/8.0),v=y+view.y(frame.points[i+1]/8.0);
            int type=frame.points[i+2],r=type==3?2:4;
            int color=switch(type){case 0->UiStyle.CT;case 1->UiStyle.T;case 2->0xffffcd52;default->0xffa7ffab;};
            if(type==2) {
                g.fill(u-r-1,v-r-1,u+r+1,v+r+1,0xff08121b);
                g.fill(u-r,v-r,u+r,v+r,color);
            } else VanillaIcons.mapMark(g,u,v,2*r+4,color,false);
        }
        g.disableScissor();
        g.drawString(font,Component.translatable("pixelstrike.tab.round",frame.round),x,8,UiStyle.WHITE);
        if(!frame.event.isEmpty())
            g.drawCenteredString(font,font.plainSubstrByWidth(frame.event,Math.max(0,w-120)),width/2,8,UiStyle.ACCENT);
        g.drawString(font,"ESC",x+w-20,8,UiStyle.MUTED);
        int bar=height-24;
        g.fill(x,bar,x+w,bar+4,0xff253449);
        g.fill(x,bar,x+(int)(w*time/duration()),bar+4,UiStyle.ACCENT);
        g.drawCenteredString(font,(paused || time>=duration()?"▶":"⏸")+"   "+(int)(time/20)+" / "+duration()/20+" s",width/2,bar+8,UiStyle.WHITE);
    }
}
