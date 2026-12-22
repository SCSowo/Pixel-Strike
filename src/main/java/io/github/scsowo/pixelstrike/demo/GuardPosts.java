package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

/** Sample cover locally at the objective. A post is reserved until the bot leaves or dies. */
final class GuardPosts {
    private record Option(Vec3 feet,double score) {}
    private static final int[] HEIGHTS={0,1,-1,2,-2};

    static boolean visible(Mob bot,Vec3 feet,Vec3 target) {
        var eye=feet.add(0,bot.getEyeHeight(),0);
        return !RoundUtility.obscured(eye,target) && clear(bot,eye,target);
    }

    private static boolean clear(Mob bot,Vec3 a,Vec3 b) {
        return bot.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,bot)).getType()==HitResult.Type.MISS;
    }

    private static int walls(Mob bot,Vec3 feet) {
        var chest=feet.add(0,1.05,0);
        boolean x=!clear(bot,chest,chest.add(-1.7,0,0)) || !clear(bot,chest,chest.add(1.7,0,0));
        boolean z=!clear(bot,chest,chest.add(0,0,-1.7)) || !clear(bot,chest,chest.add(0,0,1.7));
        return (x?1:0)+(z?1:0);
    }

    private static Vec3 stand(Mob bot,BlockPos base,int[] bounds) {
        var level=(ServerLevel)bot.level();
        if(!level.hasChunkAt(base) || bounds.length>0 && !Arena.inside(bounds,base,true)
                || !level.getWorldBorder().isWithinBounds(base)) return null;
        for(int dy:HEIGHTS) {
            var floor=base.above(dy).below();
            var shape=level.getBlockState(floor).getCollisionShape(level,floor);
            if(shape.isEmpty() || !level.getFluidState(floor.above()).isEmpty()) continue;
            var p=Vec3.atBottomCenterOf(floor).add(0,shape.max(Direction.Axis.Y),0);
            var box=new AABB(p.x-.31,p.y,p.z-.31,p.x+.31,p.y+1.81,p.z+.31);
            if(level.noCollision(bot,box) && !RoundUtility.burning(p)) return p;
        }
        return null;
    }

    static Vec3 pick(Guards.Guard bot,Vec3 target,boolean planted,int[] bounds,List<Vec3> occupied) {
        var options=new ArrayList<Option>();
        var center=BlockPos.containing(target);
        int max=planted?11:8;
        for(int x=-max;x<=max;x++) for(int z=-max;z<=max;z++) {
            int r2=x*x+z*z;
            if(r2<9 || r2>max*max || ((x+z)&1)!=0) continue;
            var feet=stand(bot,center.offset(x,0,z),bounds);
            if(feet==null) continue;
            // A post within eight blocks of both objectives must still defend the assigned one.
            if(!planted && !bot.t && bot.alternate!=null
                    && !BotRules.guarding(bot.site,bot.alternateSite,BlockPos.containing(feet))) continue;
            double spacing=64;
            for(var other:occupied) spacing=Math.min(spacing,feet.distanceToSqr(other));
            if(spacing<4) continue;
            double score=BotRules.postScore(visible(bot,feet,target),walls(bot,feet),Math.sqrt(spacing),Math.sqrt(r2),planted);
            options.add(new Option(feet,score+bot.getRandom().nextDouble()*2));
        }
        options.sort(Comparator.comparingDouble(Option::score).reversed());
        // Bound path searches even when the nearest cover is on an inaccessible roof.
        for(int i=0;i<Math.min(3,options.size());i++) {
            var feet=options.get(i).feet;
            var path=bot.getNavigation().createPath(BlockPos.containing(feet),0);
            if(path!=null && path.canReach()) return feet;
        }
        return target;
    }
}
