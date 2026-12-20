package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class C4Rollback {
    @GameTest(template="rollback",timeoutTicks=80)
    public static void attachmentsAndInventory(GameTestHelper h) {
        var level=h.getLevel();
        var base=h.absolutePos(new BlockPos(3,3,3));
        var sign=base.east();
        var box=base.south(2);
        level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(base.above(),Blocks.ANVIL.defaultBlockState());
        var state=Blocks.CRIMSON_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,Direction.EAST);
        level.setBlockAndUpdate(sign,state);
        var text=(SignBlockEntity)level.getBlockEntity(sign);
        text.setText(new SignText().setMessage(0,Component.literal("A")),true);
        level.setBlockAndUpdate(box,Blocks.CHEST.defaultBlockState());
        var chest=(ChestBlockEntity)level.getBlockEntity(box);
        chest.setItem(0,new ItemStack(Items.DIAMOND,7));
        var contents=chest.saveWithFullMetadata();
        var writing=text.saveWithFullMetadata();

        h.runAfterDelay(5,()->{
            // The random outer ring removed the support, but selected neither the sign nor the anvil.
            for(var pos:new BlockPos[]{base,box}) {
                BlockSnapshot.record(level,pos,level.getBlockState(pos));
                BlockSnapshot.breakBlock(level,pos);
            }
            BlockSnapshot.record(level,box,level.getBlockState(box));
        });
        h.runAfterDelay(14,()->{
            h.assertTrue(level.getBlockState(base).isAir() && level.getBlockState(box).isAir(),"blast did not remove blocks");
            h.assertTrue(level.getBlockState(sign)==state && level.getBlockState(base.above()).is(Blocks.ANVIL),"indirect damage");
            BlockSnapshot.restore(level);
            // A directly selected wall sign must keep its text, even if it is restored before the wall.
            BlockSnapshot.record(level,sign,state);
            BlockSnapshot.record(level,base,level.getBlockState(base));
            BlockSnapshot.breakBlock(level,sign);
            BlockSnapshot.breakBlock(level,base);
            BlockSnapshot.restore(level);
        });
        h.runAfterDelay(46,()->{
            h.assertTrue(level.getBlockState(base).is(Blocks.STONE) && level.getBlockState(base.above()).is(Blocks.ANVIL),"anvil fell");
            h.assertTrue(level.getBlockState(sign)==state && level.getBlockEntity(sign).saveWithFullMetadata().equals(writing),"sign changed");
            h.assertTrue(level.getBlockState(box).is(Blocks.CHEST) && level.getBlockEntity(box).saveWithFullMetadata().equals(contents),"inventory changed");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(base).inflate(4)).isEmpty(),"duplicated drops");
            h.assertTrue(BlockSnapshot.size()==0,"stale snapshots");
            h.succeed();
        });
    }
}
