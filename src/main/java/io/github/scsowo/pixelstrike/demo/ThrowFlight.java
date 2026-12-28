package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** One tick of grenade physics, with no sounds, damage, item consumption or world edits. */
public final class ThrowFlight {
    public enum State { FLYING, DETONATE, LOST }

    final Kind kind;
    private final BiFunction<Vec3,Vec3,BlockHitResult> trace;
    private final Predicate<BlockPos> inside;
    private final Predicate<Vec3> burning;
    private Vec3 pos;
    Vec3 velocity;
    int age;
    private boolean impact;
    private Vec3 normal=Vec3.ZERO;

    public static ThrowFlight start(Player owner,Kind kind,ThrowPower power,
                                    Predicate<BlockPos> arena,Predicate<Vec3> burning) {
        return aimed(owner,kind,power,owner.getLookAngle(),arena,burning);
    }

    static ThrowFlight aimed(LivingEntity owner,Kind kind,ThrowPower power,Vec3 aim,
                             Predicate<BlockPos> arena,Predicate<Vec3> burning) {
        var level=owner.level();
        BiFunction<Vec3,Vec3,BlockHitResult> trace=(a,b)->level.clip(
                new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
        var pos=owner.getEyePosition();
        var lower=pos.add(0,-.5*(1-power.strength),0);
        if(power!=ThrowPower.HIGH && trace.apply(pos,lower).getType()==HitResult.Type.MISS)
            pos=lower;
        // Player move packets overwrite xo/yo/zo via absMoveTo. Use the previous tick instead.
        var movement=owner.position().subtract(owner.xOld,owner.yOld,owner.zOld);
        if(owner instanceof net.minecraft.server.level.ServerPlayer p)
            movement=MatchMovement.displacement(p,movement);
        return new ThrowFlight(kind,pos,power.velocity(aim,movement),trace,
                p->arena.test(p) && level.hasChunkAt(p),burning);
    }

    ThrowFlight(Kind kind,Vec3 pos,Vec3 velocity,BiFunction<Vec3,Vec3,BlockHitResult> trace,
                Predicate<BlockPos> inside,Predicate<Vec3> burning) {
        this.kind=kind;
        this.pos=pos;
        this.velocity=velocity;
        this.trace=trace;
        this.inside=inside;
        this.burning=burning;
    }

    public Vec3 position() {return pos;}
    public boolean impact() {return impact;}
    public Vec3 normal() {return normal;}

    record Preview(Vec3 end,Vec3 approach,int ticks,boolean banked) {}

    /** Predict only the remaining flight, without consuming the live projectile or its fuse. */
    Preview preview() {
        var preview=new ThrowFlight(kind,pos,velocity,trace,inside,burning);
        preview.age=age;
        Vec3 approach=pos;
        boolean banked=false;
        State state;
        do {
            state=preview.advance();
            if(preview.impact && preview.normal.y==0) banked=true;
            if(preview.age==kind.fuse-5) approach=preview.position();
        } while(state==State.FLYING);
        return state==State.DETONATE?new Preview(preview.position(),approach,preview.age-age,banked):null;
    }

    Vec3 predictedEnd() {
        var prediction=preview();
        return prediction==null?null:prediction.end();
    }

    public State advance() {
        impact=false;
        normal=Vec3.ZERO;
        var next=pos.add(velocity);
        boolean edge=!inside.test(BlockPos.containing(next));
        if(edge) {
            if(kind!=Kind.SMOKE || !inside.test(BlockPos.containing(pos))) return State.LOST;
            // Resolve the last loaded segment before crossing a wall at the arena boundary.
            next=smokeEndpoint(pos,next,inside);
        }
        var hit=trace.apply(pos,next);
        boolean floor=hit.getType()==HitResult.Type.BLOCK && hit.getDirection()==Direction.UP;
        if(hit.getType()==HitResult.Type.BLOCK) {
            normal=Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            pos=hit.getLocation().add(normal.scale(.04));
            impact=velocity.lengthSqr()>.08;
            if(kind==Kind.SMOKE) {
                // Keep more tangential speed on skips without excessive vertical rebounds.
                var perpendicular=normal.scale(velocity.dot(normal));
                velocity=velocity.subtract(perpendicular).scale(.70).subtract(perpendicular.scale(.60));
            } else velocity=bounce(velocity,normal);
        } else pos=next;
        velocity=velocity.scale(.985).add(0,-.05,0);
        age++;
        if((edge && hit.getType()==HitResult.Type.MISS) || age>=kind.fuse || (floor && kind==Kind.FIRE)
                || (kind==Kind.SMOKE && (burning.test(pos) || floor && velocity.lengthSqr()<.01)))
            return State.DETONATE;
        return State.FLYING;
    }

    // Only called on a boundary crossing. Stop within 1/256 of the step without
    // tracing into an unloaded chunk or placing smoke outside the play area.
    static Vec3 smokeEndpoint(Vec3 inside,Vec3 outside,Predicate<BlockPos> allowed) {
        for(int i=0;i<8;i++) {
            var mid=inside.lerp(outside,.5);
            if(allowed.test(BlockPos.containing(mid))) inside=mid;
            else outside=mid;
        }
        return inside;
    }

    static Vec3 bounce(Vec3 velocity,Vec3 normal) {
        return velocity.subtract(normal.scale(2*velocity.dot(normal))).scale(.48);
    }
}
