package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class GuardRouteGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void coverAndSpacing(GameTestHelper h) {
        var w=h.getLevel();
        var base=h.absolutePos(new BlockPos(4,2,4));
        var box=Arena.zone(base.offset(-4,0,-4),base.offset(4,2,4));
        for(var p:BlockPos.betweenClosed(base.offset(-4,-1,-4),base.offset(4,3,4))) {
            int dx=p.getX()-base.getX(),dz=p.getZ()-base.getZ();
            boolean wall=(dx==4 && dz>=2 || dz==4 && dx>=2) && p.getY()<base.getY()+3;
            w.setBlockAndUpdate(p,(wall || p.getY()<base.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        }
        var bot=Guards.TYPE.get().create(w);
        var bomb=Vec3.atCenterOf(base);
        bot.moveTo(bomb.x,base.getY(),bomb.z,0,0);
        bot.setOnGround(true);
        for(int side:new int[]{-1,1}) {
            var shoulder=BotTactics.shoulder(bot.position(),bomb.add(8,0,0),side);
            h.assertTrue(GuardPosts.reachable(bot,shoulder,box)!=null,"missing reachable peek "+side);
        }
        h.assertTrue(GuardPosts.reachable(bot,bomb.add(12,0,0),box)==null,"peek outside map");
        h.assertTrue(GuardPosts.closeEnough(bot.position(),bot.position().add(1,1,0)),"nearby raised post");
        h.assertTrue(!GuardPosts.closeEnough(bot.position(),bot.position().add(0,3,0)),"wrong floor");
        var detour=GuardPosts.detour(bot,bomb.add(10,0,0),box,1);
        h.assertTrue(detour!=null && Math.abs(detour.z-bomb.z)>=2,"no reachable side route");
        var entry=GuardPosts.opening(bot,Vec3.atBottomCenterOf(base),bomb.add(12,0,0),box);
        h.assertTrue(entry!=null && entry.x>bomb.x,"failed to find an open approach");
        var post=GuardPosts.pick(bot,bomb,true,box,java.util.List.of(),null);
        h.assertTrue(BlockPos.containing(post).equals(base.offset(3,0,3)),"missed covered corner "+post);
        var next=GuardPosts.pick(bot,bomb,true,box,java.util.List.of(post),null);
        h.assertTrue(next.distanceToSqr(post)>=16 && next.distanceToSqr(bomb)>=9,"crowded posts "+next);
        h.assertTrue(GuardPosts.visible(bot,next,bomb),"blocked line to bomb");
        var flank=GuardPosts.pick(bot,bomb,true,box,java.util.List.of(post),entry);
        h.assertTrue(GuardPosts.visible(bot,flank,bomb) && flank.distanceToSqr(post)>=4,
                "entry bonus displaced bomb coverage or stacked guards");
        w.setBlockAndUpdate(base.offset(2,1,2),Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(base.offset(2,0,2),Blocks.STONE.defaultBlockState());
        h.assertTrue(!GuardPosts.visible(bot,post,bomb),"saw through wall");
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void avoidFire(GameTestHelper h) {
        var w=h.getLevel();
        var base=h.absolutePos(new BlockPos(4,2,4));
        for(var p:BlockPos.betweenClosed(base.offset(-4,-1,-4),base.offset(4,3,4)))
            w.setBlockAndUpdate(p,(p.getY()<base.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        var bot=Guards.TYPE.get().create(w);
        var start=Vec3.atBottomCenterOf(base.west(3));
        bot.moveTo(start.x,start.y,start.z,0,0);
        bot.setOnGround(true);
        try {
            RoundUtility.addFlame(bot,Vec3.atBottomCenterOf(base));
            var path=bot.getNavigation().createPath(base.east(3),0);
            h.assertTrue(path!=null && path.canReach(),"could not route around fire");
            for(int i=0;i<path.getNodeCount();i++)
                h.assertTrue(!RoundUtility.burning(path.getEntityPosAtNode(bot,i)),"walked into fire");
            RoundUtility.addFlame(bot,start);
            var escape=bot.getNavigation().createPath(base.east(3),0);
            h.assertTrue(escape!=null && escape.canReach(),"could not leave fire");
        } finally {RoundUtility.clear(w);}
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=240)
    public static void climbBothWays(GameTestHelper h) {
        var w=h.getLevel();
        var base=h.absolutePos(new BlockPos(4,2,4));
        for(var p:BlockPos.betweenClosed(base.offset(-3,-1,-2),base.offset(3,6,2))) {
            int x=p.getX()-base.getX(),y=p.getY()-base.getY();
            w.setBlockAndUpdate(p,(y<0 || x>0 && y<4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
        for(int i=0;i<4;i++) w.setBlockAndUpdate(base.above(i),
                Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.WEST));
        var bot=Guards.TYPE.get().create(w);
        var from=Vec3.atBottomCenterOf(base.west(2));
        var to=base.east(2).above(4);
        bot.moveTo(from.x,from.y,from.z,0,0);
        bot.setOnGround(true);
        w.addFreshEntity(bot);
        var path=bot.getNavigation().createPath(to,0);
        h.assertTrue(path!=null && path.canReach(),"no path up the ladder "+(path==null?null:path.getEndNode())+" from "+base);
        bot.getNavigation().moveTo(path,1.2);
        h.startSequence().thenWaitUntil(()->h.assertTrue(bot.onGround() && bot.blockPosition().equals(to),"ascending "+bot.position()))
                .thenExecute(()->{
                    var back=bot.getNavigation().createPath(BlockPos.containing(from),0);
                    h.assertTrue(back!=null && back.canReach(),"no return path");
                    bot.getNavigation().moveTo(back,1.2);
                }).thenWaitUntil(()->h.assertTrue(bot.distanceToSqr(from)<.6,"descending "+bot.position()))
                .thenExecute(bot::discard).thenSucceed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void surfaceFire(GameTestHelper h) {
        var w=h.getLevel();
        var origin=h.absolutePos(new BlockPos(2,2,2));
        for(var p:BlockPos.betweenClosed(origin,origin.offset(5,5,2))) w.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
        var materials=new Block[]{Blocks.GLASS,Blocks.IRON_BLOCK,Blocks.STONE_STAIRS,Blocks.OAK_PLANKS};
        for(int i=0;i<materials.length;i++) w.setBlockAndUpdate(origin.offset(i,i,0),materials[i].defaultBlockState());
        w.setBlockAndUpdate(origin.south(),Blocks.STONE_SLAB.defaultBlockState());
        var slab=RoundUtility.surface(w,origin.south());
        h.assertTrue(slab!=null && Math.abs(slab.y-origin.getY()-.58)<.001,"slab flame height");
        h.assertTrue(RoundUtility.surface(w,origin.south(2))==null,"fire floating on air");
        var points=FlameSpread.from(Vec3.atBottomCenterOf(origin.above()).add(0,.04,0),
                p->p.getZ()==origin.getZ() && p.getX()>=origin.getX() && p.getX()<=origin.getX()+3?
                    RoundUtility.surface(w,p):null,(a,b)->RoundUtility.clearStep(w,null,a,b));
        h.assertTrue(points.size()==4,"not all non-air steps caught fire "+points);
        h.succeed();
    }
}
