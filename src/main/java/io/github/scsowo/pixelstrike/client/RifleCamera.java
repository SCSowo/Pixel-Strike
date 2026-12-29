package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.CompetitiveGuns;
import io.github.scsowo.pixelstrike.demo.RifleAccuracy;
import io.github.scsowo.pixelstrike.demo.RifleAccuracy.Offset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ViewportEvent;

/** Render-only kick. The server applies the full pattern relative to unmodified mouse input. */
public final class RifleCamera {
    private static final float FOLLOW=.45f;
    private static RifleCamera active;

    private final String gun;
    private final RifleAccuracy burst=new RifleAccuracy();
    private Offset target,pending;
    private float fromRight;
    private double fired;

    RifleCamera(String gun) {this.gun=gun;}

    static void clear() {active=null;}

    private static boolean holdingRifle(LocalPlayer p) {
        return p!=null && p.isAlive() && !p.isSpectator() && CompetitiveGuns.hipFireOnly(p.getMainHandItem());
    }

    public static boolean fire() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(!holdingRifle(p)) return false;
        String id=p.getMainHandItem().getTag().getString("GunId");
        if(active==null || !id.equals(active.gun)) active=new RifleCamera(id);
        active.shot(p.tickCount);
        return true;
    }

    void shot(int tick) {
        pending=burst.predict(gun,tick);
    }

    // Only horizontal drift eases towards the next sample.
    private float lateral(float age) {
        float t=Math.max(0,1-age/1.5f);
        return target.right()+(fromRight-target.right())*t*t;
    }

    static float follow(float age,int recoveryTicks) {
        float t=Math.max(0,Math.min(1,(age-2)/(recoveryTicks-2)));
        return 1-t*t*(3-2*t);
    }

    // Start at full pitch on the firing frame. Retrigger the envelope on each
    // shot, without carrying residual impact into the next spray sample.
    static float kick(String gun,float age) {
        final float duration=7f; // 350 ms at 20 TPS
        if(age<0 || age>=duration) return 0;
        float degrees=switch(gun) {
            case CompetitiveGuns.AK -> 1.375f;
            case CompetitiveGuns.M4A4 -> 1.42f;
            case CompetitiveGuns.M4 -> 1.02f;
            default -> 0f;
        };
        float t=age/duration;
        return degrees*(1-t)*(1-t)*(1+t);
    }

    record Angles(float yaw,float rise,float roll) {}

    Angles frame(double now) {
        float age=(float)(now-fired);
        if(pending!=null) {
            // TaCZ may submit the shot before the frame's tick updates. Anchor
            // both the previous drift and the new peak on the render clock.
            fromRight=target==null || age<0 ? 0 : lateral(age)*follow(age,burst.recoveryTicks());
            target=pending;
            pending=null;
            fired=now;
            age=0;
        }
        if(target==null || age>=burst.recoveryTicks() || age< -1) return null;
        age=Math.max(0,age);
        float impact=kick(gun,age);
        float gain=FOLLOW*follow(age,burst.recoveryTicks());
        return new Angles(gain*lateral(age),gain*target.up()+impact,impact*.2f);
    }

    static void apply(ViewportEvent.ComputeCameraAngles event) {
        if(active==null) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(!holdingRifle(p) || !active.gun.equals(p.getMainHandItem().getTag().getString("GunId"))) {
            clear();
            return;
        }
        var angles=active.frame(p.tickCount+event.getPartialTick());
        if(angles==null) {
            clear();
            return;
        }
        if(event.getCamera().getEntity()!=p || !mc.options.getCameraType().isFirstPerson()) return;
        event.setYaw(event.getYaw()+angles.yaw());
        event.setPitch(event.getPitch()-angles.rise());
        event.setRoll(event.getRoll()+angles.roll());
    }
}
