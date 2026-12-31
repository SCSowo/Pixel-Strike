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

    // First round: probe the approach fan for an open lane, preferring a doorway
    // with a wall to one side over an arbitrary point inside the enemy spawn.
    static Vec3 opening(Mob bot,Vec3 site,Vec3 toward,int[] bounds) {
        var axis=toward.subtract(site).multiply(1,0,1).normalize();
        if(axis.lengthSqr()<.1) return null;
        Vec3 best=null;
        double highest=-100;
        for(int i=-4;i<=4;i++) {
            var dir=axis.yRot(i*.39f);
            for(int range=10;range>=4;range-=3) {
                var feet=stand(bot,BlockPos.containing(site.add(dir.scale(range))),bounds);
                if(feet==null || !visible(bot,site,feet.add(0,1.48,0))) continue;
                double score=range+walls(bot,feet)*3-Math.abs(i)*1.5;
                if(score>highest) {highest=score;best=feet;}
                break;
            }
        }
        return best;
    }

    private static boolean clear(Mob bot,Vec3 a,Vec3 b) {
        return bot.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,bot)).getType()==HitResult.Type.MISS;
    }

    static int walls(Mob bot,Vec3 feet) {
        var chest=feet.add(0,1.05,0);
        boolean x=!clear(bot,chest,chest.add(-1.7,0,0)) || !clear(bot,chest,chest.add(1.7,0,0));
        boolean z=!clear(bot,chest,chest.add(0,0,-1.7)) || !clear(bot,chest,chest.add(0,0,1.7));
        return (x?1:0)+(z?1:0);
    }

    static Vec3 stand(Mob bot,BlockPos base,int[] bounds) {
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

    // Bound the number of path searches per manoeuvre. Never teleport to the candidate.
    static Vec3 reachable(Guards.Guard bot,Vec3 wanted,int[] bounds) {
        var feet=stand(bot,BlockPos.containing(wanted),bounds);
        if(feet==null) return null;
        var path=bot.getNavigation().createPath(BlockPos.containing(feet),0);
        return path!=null && path.canReach()?feet:null;
    }

    static boolean closeEnough(Vec3 feet,Vec3 post) {
        return Math.abs(feet.y-post.y)<=1.25 && feet.subtract(post).horizontalDistanceSqr()<=2.25;
    }

    static Vec3 detour(Guards.Guard bot,Vec3 goal,int[] bounds,int attempt) {
        var origin=bot.position();
        var forward=goal.subtract(origin).multiply(1,0,1).normalize();
        if(forward.lengthSqr()<.1) forward=new Vec3(1,0,0);
        int sign=(attempt+bot.getId())%2==0?1:-1;
        for(int i=0;i<4;i++) {
            double side=(i%2==0?sign:-sign)*(i<2?3:2);
            var wanted=origin.add(forward.scale(i<2?1:-2)).add(-forward.z*side,0,forward.x*side);
            var feet=reachable(bot,wanted,bounds);
            if(feet!=null) return feet;
        }
        return null;
    }

    static Vec3 pick(Guards.Guard bot,Vec3 target,boolean planted,int[] bounds,List<Vec3> occupied,Vec3 entry) {
        var options=new ArrayList<Option>();
        var center=BlockPos.containing(target);
        int max=planted?11:8;
        var opening=entry==null?null:entry.add(0,1.48,0);
        var deeper=opening==null?null:opening.add(entry.subtract(target).multiply(1,0,1).normalize().scale(4));
        var partners=new ArrayList<Vec3>();
        boolean offAngle=!planted && !bot.t && !occupied.isEmpty() && bot.getRandom().nextInt(5)==0;
        if(opening!=null) for(var mate:occupied)
            if(mate.distanceToSqr(target)<16*16 && visible(bot,mate,opening)) partners.add(mate);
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
            int cover=walls(bot,feet);
            boolean seesSite=visible(bot,feet,target);
            double score=BotRules.postScore(seesSite,cover,Math.sqrt(spacing),Math.sqrt(r2),planted);
            if(offAngle && seesSite && cover>0 && opening!=null && visible(bot,feet,opening)) {
                var sight=opening.subtract(target).multiply(1,0,1).normalize();
                if(Math.abs(sight.dot(feet.subtract(target).multiply(1,0,1).normalize()))<.48) score+=10;
            }
            if(bot.role==BotTactics.Role.SNIPER && seesSite) score+=Math.sqrt(r2)*0.9;
            if(seesSite && opening!=null && visible(bot,feet,opening)) {
                double angle=0;
                for(var mate:partners) angle+=BotAngles.crossfire(feet,mate,entry);
                boolean hidden=cover>0 && !clear(bot,feet.add(0,bot.getEyeHeight(),0),deeper);
                score+=BotAngles.postBonus(true,hidden,cover,angle/Math.max(1,partners.size()));
            }
            options.add(new Option(feet,score+Guards.state().posts.bonus(feet)+bot.getRandom().nextDouble()*2));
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
