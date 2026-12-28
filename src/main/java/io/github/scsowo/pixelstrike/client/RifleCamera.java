package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import io.github.scsowo.pixelstrike.demo.RifleAccuracy;
import io.github.scsowo.pixelstrike.demo.RifleAccuracy.Offset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ViewportEvent;

/** Render-only kick. The server applies the full pattern relative to unmodified mouse input. */
public final class RifleCamera {
    private RifleCamera() {}
    private static final float FOLLOW=.45f;
    private static RifleAccuracy burst;
    private static Offset from,target;
    private static double fired;
    private static String gun;

    static void clear() {burst=null;}

    private static boolean playing(LocalPlayer p) {
        return p!=null && (ClientMovement.active(p) || ShopScreen.enrolled() && !ShopScreen.paused()
                && p.isAlive() && !p.isSpectator() && !MatchView.halftime());
    }

    public static boolean fire() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(!playing(p) || !CompetitiveGuns.hipFireOnly(p.getMainHandItem())) return false;
        String id=p.getMainHandItem().getTag().getString("GunId");
        double now=p.tickCount+(double)mc.getFrameTime();
        if(burst==null || !id.equals(gun)) {
            burst=new RifleAccuracy();
            from=Offset.ZERO;
            gun=id;
        } else {
            from=new Offset(value(from.right(),target.right(),now),value(from.up(),target.up(),now));
        }
        fired=now;
        target=burst.predict(id,p.tickCount);
        return true;
    }

    private static float value(float start,float end,double now) {
        float age=(float)Math.max(0,now-fired);
        if(age<1.5f) {
            float t=1-age/1.5f;
            return end+(start-end)*t*t;
        }
        float t=net.minecraft.util.Mth.clamp((age-2)/(burst.recoveryTicks()-2),0f,1f);
        return end*(1-t*t*(3-2*t));
    }

    static void apply(ViewportEvent.ComputeCameraAngles event) {
        if(burst==null) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(!playing(p) || !p.getMainHandItem().hasTag() || !gun.equals(p.getMainHandItem().getTag().getString("GunId"))) {
            clear();
            return;
        }
        double now=p.tickCount+event.getPartialTick();
        if(now-fired>=burst.recoveryTicks() || now<fired-1) {
            clear();
            return;
        }
        if(event.getCamera().getEntity()!=p || !mc.options.getCameraType().isFirstPerson()) return;
        event.setYaw(event.getYaw()+FOLLOW*value(from.right(),target.right(),now));
        event.setPitch(event.getPitch()-FOLLOW*value(from.up(),target.up(),now));
    }
}
