package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.*;

/** Extend the walking graph only at ladders. The normal path finder chooses between stairs and rungs. */
final class GuardNavigation extends GroundPathNavigation {
    private int waited;
    GuardNavigation(Mob mob,Level level) {super(mob,level);}

    private static boolean rung(BlockGetter world,BlockPos p) {
        return world.getBlockState(p).is(BlockTags.CLIMBABLE);
    }

    private static final class Steps extends WalkNodeEvaluator {
        @Override public BlockPathTypes getBlockPathType(BlockGetter world,int x,int y,int z,Mob mob) {
            var type=super.getBlockPathType(world,x,y,z,mob);
            if(type!=BlockPathTypes.OPEN) return type;
            var p=new BlockPos(x,y,z);
            return rung(world,p) || rung(world,p.below()) ? BlockPathTypes.WALKABLE : type;
        }
        @Override protected double getFloorLevel(BlockPos p) {
            if(rung(level,p) || rung(level,p.below())) return p.getY();
            return super.getFloorLevel(p);
        }
        @Override public int getNeighbors(Node[] out,Node node) {
            int count=super.getNeighbors(out,node);
            var here=node.asBlockPos();
            if(rung(level,here)) count=addStep(out,count,here.above());
            if(rung(level,here.below())) count=addStep(out,count,here.below());
            if(!RoundUtility.hasFire()) return count;
            var from=Vec3.atBottomCenterOf(here);
            boolean inside=RoundUtility.burning(from);
            int accepted=0;
            for(int i=0;i<count;i++) {
                var next=out[i];
                var to=Vec3.atBottomCenterOf(next.asBlockPos());
                if(!inside && (RoundUtility.burning(to) || RoundUtility.burning(from.lerp(to,.5)))) continue;
                if(inside && RoundUtility.burning(to)) next.costMalus=Math.max(next.costMalus,4);
                out[accepted++]=next;
            }
            return accepted;
        }
        private int addStep(Node[] out,int count,BlockPos p) {
            var type=getCachedBlockType(mob,p.getX(),p.getY(),p.getZ());
            if(type!=BlockPathTypes.WALKABLE) return count;
            var node=getNode(p);
            if(!node.closed) {
                node.type=type;
                node.costMalus=Math.max(node.costMalus,.6f);
                out[count++]=node;
            }
            return count;
        }
    }

    @Override protected PathFinder createPathFinder(int limit) {
        nodeEvaluator=new Steps();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator,limit);
    }
    @Override protected boolean canUpdatePath() {
        return super.canUpdatePath() || mob.onClimbable() || rung(level,mob.blockPosition().below());
    }

    @Override public void tick() {
        // Fire can spread after the path was created.
        if(!isDone() && RoundUtility.hasFire() && !RoundUtility.burning(mob.position())) {
            var next=path.getNextEntityPos(mob);
            if(RoundUtility.burning(next) || RoundUtility.burning(mob.position().lerp(next,.5))) {
                stop();
                mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
                return;
            }
        }
        if(!isDone() && mob instanceof Guards.Guard guard && mob.onGround() && !mob.onClimbable()
                && guard.yieldToMate(path.getNextEntityPos(mob),rung(level,path.getNextNodePos()))) {
            if(++waited<=12) {
                mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
                return;
            }
        } else waited=0;
        if(!isDone() && climb()) return;
        super.tick();
    }

    private boolean climb() {
        var next=path.getNextNodePos();
        var feet=mob.blockPosition();
        if(!rung(level,feet) && !rung(level,feet.below())) return false;
        double dx=next.getX()+.5-mob.getX(),dz=next.getZ()+.5-mob.getZ();
        double dy=next.getY()-mob.getY();
        if(next.getX()!=feet.getX() || next.getZ()!=feet.getZ()) {
            // Keep the bot at the lip until it has actually moved onto the landing.
            if(mob.onGround() || Math.abs(dy)>.35 || !rung(level,feet.below())) return false;
            mob.setDeltaMovement(Mth.clamp(dx,-.16,.16),Mth.clamp(dy,0,.12),Mth.clamp(dz,-.16,.16));
            return true;
        }
        if(!rung(level,next) && !rung(level,next.below())) return false;
        if(Math.abs(dy)<.06 && dx*dx+dz*dz<.04) {
            path.advance();
            if(path.isDone()) return false;
            mob.setDeltaMovement(0,0,0);
        } else {
            mob.setDeltaMovement(Mth.clamp(dx,-.14,.14),Mth.clamp(dy,-.14,.22),Mth.clamp(dz,-.14,.14));
        }
        return true;
    }
}
