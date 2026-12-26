package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.RadarFloor;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class RadarView {
    private static final int PLANTED_C4=-1;
    private record Dot(double x,double z,int kind,long tick,double height) {
        int alpha(float partial) {
            return (int)(255*Mth.clamp((24-(world.getGameTime()-tick+partial))/20f,0,1));
        }
    }
    // Only kind 0 survives for a living teammate in the latest server snapshot.
    public static boolean stackPlayer(net.minecraft.world.entity.player.Player player) {
        if(world!=player.level() || map==null || !map.getBoolean("stacking")
                || world.getGameTime()-received>12 || ShopScreen.paused()) return false;
        Dot dot=dots.get(player.getId());
        return dot!=null && dot.kind==0;
    }

    static boolean insideArena(BlockPos pos) {
        return map==null || world!=Minecraft.getInstance().level || !map.contains("bounds")
                || Arena.inside(map.getIntArray("bounds"),pos,true);
    }

    public static boolean groundEquipment(net.minecraft.world.entity.item.ItemEntity item) {
        return world!=null && world==item.level() && (ShopScreen.paused() || world.getGameTime()-received<30)
                && (io.github.scsowo.pixelstrike.demo.RoundLoot.temporary(item.getItem())
                || loot.contains(item.getId()) && io.github.scsowo.pixelstrike.demo.RoundLoot.physical(item.getItem()));
    }
    private static final Set<Integer> loot=new HashSet<>();
    private static final Map<Integer,Dot> dots=new HashMap<>();
    private static ClientLevel world;
    private static CompoundTag map;
    private static RadarFloor floor;
    private static boolean dirty;
    private static DynamicTexture texture;
    private static ResourceLocation resource;
    private static RadarFloor.Area area;
    private static int left,top,size,row;
    private static long received;
    private static void clear() {
        if(resource!=null) Minecraft.getInstance().getTextureManager().release(resource);
        loot.clear();
        floor=null; texture=null; resource=null; world=null; map=null;
        dots.clear();
    }
    private static void layout(Minecraft mc,CompoundTag n) {
        world=mc.level;
        area=RadarFloor.area(n,mc.player.blockPosition());
        left=area.left(); top=area.top(); size=area.size();
        floor=new RadarFloor(size);
        dirty=true;
        texture=new DynamicTexture(size,size,true);
        resource=mc.getTextureManager().register("pixelstrike_radar",texture);
        row=0;
    }
    public static void accept(CompoundTag n) {
        if(n.getString("overlay").equals("hands")) {ObjectiveHands.accept(n);return;}
        if(n.getString("overlay").equals("utility")) {TacticalReplay.utility(n);UtilityView.accept(n);return;}
        if(n.contains("overlay")) {MatchView.overlay(n);return;}
        var mc=Minecraft.getInstance();
        if(n.isEmpty() || mc.level==null || mc.player==null) {clear();UtilityView.clear();return;}
        if(world!=mc.level || map==null || map.getBoolean("attack")!=n.getBoolean("attack")
                || map.getBoolean("broadcast")!=n.getBoolean("broadcast")) {
            clear(); layout(mc,n);
        }
        if (map!=null && n.getInt("round")!=map.getInt("round")) dots.clear();
        received=world.getGameTime();
        map=n;
        loot.clear();
        for (int id:n.getIntArray("loot")) loot.add(id);
        if(n.contains("pickupC4")) loot.add(n.getInt("pickupC4"));
        if(n.contains("carrierId")) dots.values().removeIf(d->d.kind==2);
        if(n.getBoolean("broadcast")) dots.clear();
        else dots.values().removeIf(d -> d.kind==0);
        if(!n.getBoolean("planted")) dots.remove(PLANTED_C4);
        else dots.entrySet().removeIf(e->e.getValue().kind==2 && e.getKey()!=PLANTED_C4);
        var list=n.getList("dots",11);
        TacticalReplay.capture(n,left,top,size,received);
        for(int i=0;i<list.size();i++) {
            int[] d=list.getIntArray(i);
            dots.put(d[0],new Dot(d[1]/8.0,d[2]/8.0,d[3],received,d.length>4?d[4]/8.0:Double.NaN));
        }
    }

    static net.minecraft.world.entity.item.ItemEntity target(Minecraft mc) {
        if (map==null || map.getBoolean("locked") || loot.isEmpty() || mc.level!=world || mc.player==null || mc.player.isSpectator()
                || !mc.player.isAlive() || mc.screen!=null || ShopScreen.paused() || mc.player.isUsingItem()
                || !dots.containsKey(mc.player.getId())) return null;
        var eye=mc.player.getEyePosition();
        var end=eye.add(mc.player.getLookAngle().scale(3.5));
        double best=mc.hitResult!=null && mc.hitResult.getType()!=net.minecraft.world.phys.HitResult.Type.MISS
                ? eye.distanceToSqr(mc.hitResult.getLocation())+.001 : 12.26;
        int id=-1;
        for(int candidate:loot) {
            var e=world.getEntity(candidate);
            if(!(e instanceof net.minecraft.world.entity.item.ItemEntity item) || !e.isAlive()) continue;
            if(map.getBoolean("equipmentOnly") && !io.github.scsowo.pixelstrike.demo.RoundLoot.resultEquipment(item.getItem())) continue;
            if(!io.github.scsowo.pixelstrike.demo.RoundLoot.gun(item.getItem())
                    && mc.player.getInventory().getFreeSlot()<0
                    && mc.player.getInventory().getSlotWithRemainingSpace(item.getItem())<0) continue;
            var hit=e.getBoundingBox().inflate(.24).clip(eye,end);
            if(hit.isPresent() && eye.distanceToSqr(hit.get())<best) {
                best=eye.distanceToSqr(hit.get());
                id=candidate;
            }
        }
        return id<0 ? null : (net.minecraft.world.entity.item.ItemEntity)world.getEntity(id);
    }

    static boolean take(Minecraft mc) {
        var item=target(mc);
        if(item==null) return false;
        int id=item.getId();
        mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot(
                mc.player.getYRot(),mc.player.getXRot(),mc.player.onGround()));
        PixelStrikeNetwork.CHANNEL.sendToServer(new PixelStrikeNetwork.Pickup(id));
        return true;
    }

    private static void rebuild(Minecraft mc) {
        floor.rebuild(map,area,mc.player.blockPosition());
        for(int i=0;i<size*size;i++) texture.getPixels().setPixelRGBA(i%size,i/size,floor.color(i));
        texture.upload();
        TacticalReplay.floor(map,floor,size);
        dirty=false;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        ShopScreen.tick(mc);
        SpawnPanel.tickPreview(mc);
        ZonePreview.tick(mc);
        while(ArenaKeys.MENU.consumeClick()) if(mc.player!=null && mc.screen==null
                && !SpawnPanel.resume(mc) && !ZonePreview.resume(mc))
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("open",0,""));
        if(world==null) return;
        if(world!=mc.level || (!ShopScreen.paused() && world.getGameTime()-received>30)) {clear();return;}
        var p=new BlockPos.MutableBlockPos();
        int rows=Math.max(1,1600/size);
        for(int r=0;r<rows;r++) {
            int z=top+row;
            for(int i=0;i<size;i++) {
                int x=left+i;
                if(world.hasChunk(x>>4,z>>4)) dirty|=floor.sample(world,p,x,z,row*size+i,area.base());
            }
            if(++row==size) {
                row=0;
                if(dirty) rebuild(mc);
                break;
            }
        }
        dots.values().removeIf(d->world.getGameTime()-d.tick>=24);
    }

    // Remote allies may no longer have a client entity. Use only the current team snapshot.
    private static void remoteAllies(GuiGraphics g,Minecraft mc) {
        if(map.getBoolean("broadcast") || mc.player.isSpectator() || !dots.containsKey(mc.player.getId())) return;
        var cam=mc.gameRenderer.getMainCamera();
        var inv=new org.joml.Quaternionf(cam.rotation()).conjugate();
        for(var entry:dots.entrySet()) {
            var d=entry.getValue();
            if(d.kind!=0 || !Double.isFinite(d.height) || d.tick!=received || entry.getKey()==mc.player.getId()) continue;
            var offset=new net.minecraft.world.phys.Vec3(d.x,d.height+2.2,d.z).subtract(cam.getPosition());
            if(offset.lengthSqr()<60*60 && world.getEntity(entry.getKey())!=null) continue;
            var v=offset.toVector3f().rotate(inv);
            if(v.z>=-.1f) continue;
            var projected=mc.gameRenderer.getProjectionMatrix(mc.options.fov().get()).transformProject(v);
            if(Math.abs(projected.x)>.98 || Math.abs(projected.y)>.96) continue;
            int px=(int)((1+projected.x)*g.guiWidth()/2),py=(int)((1-projected.y)*g.guiHeight()/2);
            int ink=map.getBoolean("attack")?0xffff9bbf:0xff9cddff;
            for(int j=0;j<4;j++) g.fill(px-3+j,py+j,px+4-j,py+j+1,ink);
        }
    }
    static void drawZones(GuiGraphics g,CompoundTag map,RadarWindow view,int x,int y,boolean large,int selfX,int selfY) {
        int w=view.pixels();
        var labels=new ArrayList<RadarWindow.Icon>(4);
        for(String key:List.of("a","b","ct","t")) {
            int[] q=map.getIntArray(key);
            if(q.length!=6) continue;
            int u=x+view.x(q[0]),v=y+view.y(q[4]);
            int a=x+view.x(q[1]+1),b=y+view.y(q[5]+1);
            int color=key.equals("ct") ? 0x9cddff : key.equals("t") ? 0xff9bbf : 0xffdc84;
            g.fill(u,v,a,b,0x32000000|color);
            if(!large) g.renderOutline(u,v,a-u,b-v,0xcd000000|color);
            if(large || color==0xffdc84) {
                int cx=(u+a)/2,cy=(v+b)/2;
                if(large) {
                    var label=view.label(cx-x,cy-y,labels);
                    if(Math.abs(y+label.y()-cy)>6) g.vLine(x+label.x(),cy,y+label.y(),0x99000000|color);
                    cx=x+label.x();
                    cy=y+label.y();
                } else {
                    if(a<x || u>x+w || b<y || v>y+w) {
                        var edge=view.edge(cx-x,cy-y,selfX-x,selfY-y,8);
                        cx=x+edge.x();cy=y+edge.y();
                    } else cy=v-8<y+6 ? b+8 : v-8;
                    cy=Mth.clamp(cy,y+7,y+w-7);
                    cx=Mth.clamp(cx,x+7,x+w-7);
                    if(Math.abs(cx-selfX)<13 && Math.abs(cy-selfY)<13)
                        cx=selfX+(selfX<x+w/2?16:-16);
                    var placed=view.label(cx-x,cy-y,labels);
                    cx=x+placed.x();cy=y+placed.y();
                }
                int r=key.equals("ct")?9:6;
                g.fill(cx-r,cy-6,cx+r,cy+6,0xe5121922);
                g.drawCenteredString(Minecraft.getInstance().font,key.toUpperCase(Locale.ROOT),cx,cy-4,color);
            }
        }
    }

    @SubscribeEvent public static void draw(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(world==null || world!=mc.level || mc.player==null || mc.options.hideGui || mc.screen!=null) return;
        GuiGraphics g=e.getGuiGraphics();
        if(mc.screen==null && !MatchView.held(mc) && !MatchView.forced()) remoteAllies(g,mc);
        boolean large=map.getBoolean("broadcast") || MatchView.held(mc) || ArenaKeys.MAP.isDown();
        int w=Math.min(130,Math.min(g.guiHeight()/3,g.guiWidth()/4));
        int x=7,y=ShopScreen.enrolled() && !large?BoardLayout.playerRadarY(g.guiWidth(),g.guiHeight(),w,ShopScreen.paused()):23;
        var broadcast=map.getBoolean("broadcast") && !MatchView.held(mc) && !MatchView.forced()
                ?MatchView.broadcastLayout(g):null;
        if(broadcast!=null) {w=broadcast.radarSize();y=broadcast.radarY();}
        var focus=mc.player.isSpectator() && mc.getCameraEntity() instanceof net.minecraft.world.entity.LivingEntity p ? p : mc.player;
        var here=focus.getPosition(mc.getFrameTime());
        var view=RadarWindow.view(left,top,size,w,large,here.x,here.z);
        int selfX=x+view.x(here.x),selfY=y+view.y(here.z);
        g.fill(x-2,y-2,x+w+2,y+w+2,0xcb0b121b);
        g.blit(resource,x,y,w,w,(float)(view.west()-left),(float)(view.north()-top),
                view.span(),view.span(),size,size);
        g.enableScissor(x,y,x+w,y+w);
        drawZones(g,map,view,x,y,large,selfX,selfY);
        int carrier=map.getInt("carrierId");
        for(var entry:dots.entrySet()) {
            if(entry.getKey()==focus.getId() || entry.getKey()==PLANTED_C4) continue;
            Dot d=entry.getValue();
            int u=x+view.x(d.x),v=y+view.y(d.z);
            int alpha=d.alpha(mc.getFrameTime());
            int col=d.kind==2 || entry.getKey()==carrier ? 0xffca42 : ((d.kind==0)==map.getBoolean("attack") ? 0xff9bbf : 0x9cddff);
            if(!large && (u<x+4 || u>x+w-4 || v<y+4 || v>y+w-4)) {
                var edge=view.edge(u-x,v-y,selfX-x,selfY-y,4);
                int ex=x+edge.x(),ey=y+edge.y();
                var pose=g.pose();
                pose.pushPose();
                pose.translate(ex,ey,0);
                pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(v-selfY,u-selfX)));
                for(int i=0;i<4;i++) g.fill(i-2,i-3,i-1,4-i,alpha<<24|col);
                pose.popPose();
                continue;
            }
            if(entry.getKey()==carrier) continue;
            int r=d.kind==2 ? 3 : 2;
            if(!large && d.kind==2 && Math.abs(selfX-u)<8 && Math.abs(selfY-v)<8) {
                g.renderOutline(u-6,v-6,13,13,alpha<<24|col);
                continue;
            }
            g.fill(u-r-1,v-r-1,u+r+1,v+r+1,alpha<<24|0x101920);
            g.fill(u-r,v-r,u+r,v+r,alpha<<24|col);
            if(d.kind==2) g.fill(u-1,v-1,u+1,v+1,alpha<<24|0x412307);
        }
        // Draw the planted objective above other dots, then the focus arrow above its stem.
        boolean arrow=dots.containsKey(focus.getId());
        Dot holder=dots.get(carrier);
        if(holder!=null && carrier!=0) {
            int px=carrier==focus.getId()?selfX-x:view.x(holder.x);
            int py=carrier==focus.getId()?selfY-y:view.y(holder.z);
            if(large || px>=4 && py>=4 && px<w-4 && py<w-4) {
                var icon=arrow?view.plantedIcon(px,py,selfX-x,selfY-y):new RadarWindow.Icon(px,py);
                int u=x+icon.x(),v=y+icon.y();
                if(icon.y()!=py) g.fill(u,Math.min(v,y+py),u+1,Math.max(v,y+py),0xffffca42);
                g.fill(u-4,v-4,u+4,v+4,0xff101920);
                g.fill(u-3,v-3,u+3,v+3,0xffffca42);
                g.fill(u-1,v-1,u+1,v+1,0xff412307);
            }
        }
        Dot c4=dots.get(PLANTED_C4);
        if(c4!=null) {
            int px=view.x(c4.x),py=view.y(c4.z);
            if(!large) {
                var edge=view.edge(px,py,selfX-x,selfY-y,6);
                px=edge.x();py=edge.y();
            }
            var icon=arrow ? view.plantedIcon(px,py,selfX-x,selfY-y) : new RadarWindow.Icon(px,py);
            int u=x+icon.x(),v=y+icon.y();
            int alpha=c4.alpha(mc.getFrameTime())<<24;
            int ink=alpha|0xff6157;
            if(icon.y()!=py) {
                g.fill(x+px,Math.min(v,y+py),x+px+1,Math.max(v,y+py)+1,ink);
                g.fill(x+px-1,y+py-1,x+px+2,y+py+2,ink);
            }
            g.fill(u-5,v-5,u+5,v+5,alpha|0x1a1014);
            g.fill(u-3,v-3,u+3,v+3,ink);
            g.fill(u-2,v-2,u+2,v,alpha|0xffefe1);
            g.fill(u-2,v+1,u+2,v+2,alpha|0x581817);
        }
        if(arrow) {
            int u=selfX,v=selfY;
            var pose=g.pose();
            pose.pushPose();
            pose.translate(u,v,0);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(focus.getYRot()));
            for(int i=0;i<4;i++) g.fill(-i-1,2-2*i,i+2,6-2*i,0xff101724);
            for(int i=0;i<4;i++) g.fill(-i,3-2*i,i+1,5-2*i,0xffffffff);
            pose.popPose();
        }
        g.disableScissor();
    }
}
