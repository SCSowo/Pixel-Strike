package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class C4Item extends Item {
    public static final int PLANT_TICKS=64;
    private record Attempt(BlockPos target,Vec3 origin) {}
    private final Map<ServerPlayer,Attempt> attempts=new WeakHashMap<>();
    BlockPos placement(ServerPlayer player) {
        var attempt=attempts.get(player);
        return attempt==null?null:attempt.target;
    }
    public C4Item(Properties properties) { super(properties); }
    @Override public boolean canFitInsideContainerItems() { return false; }
    @Override public int getUseDuration(ItemStack stack) { return PLANT_TICKS; }

    private boolean valid(ServerPlayer p,ItemStack stack,Attempt a) {
        if (a==null || !p.isAlive() || p.isSpectator() || !p.onGround()
                || !RoundDemo.running() || !RoundDemo.canPlant(p) || !RoundLoot.current(stack)
                || p.position().distanceToSqr(a.origin)>.25 || !RoundDemo.atSite(a.target)
                || p.getEyePosition().distanceToSqr(Vec3.atCenterOf(a.target))>25) return false;
        var world=p.serverLevel();
        var below=a.target.below();
        return !world.isOutsideBuildHeight(a.target) && world.getBlockState(a.target).canBeReplaced()
                && !world.getBlockState(below).getCollisionShape(world,below).isEmpty();
    }
    @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level world,
            net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand) {
        try(var roomBinding=Rooms.bind(player)) {
            var stack=player.getItemInHand(hand);
            if(!RoundLoot.temporary(stack)) return net.minecraft.world.InteractionResultHolder.pass(stack);
            if(world.isClientSide()) return net.minecraft.world.InteractionResultHolder.success(stack);
            if(player instanceof ServerPlayer p && RoundDemo.running() && RoundDemo.canPlant(p))
                return new net.minecraft.world.InteractionResultHolder<>(begin(p,hand,p.blockPosition()),stack);
            return net.minecraft.world.InteractionResultHolder.fail(stack);
        }
    }

    @Override public InteractionResult useOn(UseOnContext c) {
        try(var roomBinding=Rooms.bind(c.getPlayer())) {
            // Let the server start vanilla continuous use only after validating the clicked site.
            if (c.getLevel().isClientSide()) return InteractionResult.SUCCESS;
            if (!(c.getPlayer() instanceof ServerPlayer p) || !RoundDemo.canPlant(p)) return InteractionResult.FAIL;
            var target=c.getClickedPos().above();
            if (!RoundDemo.running()) {
                if (c.getLevel().isOutsideBuildHeight(target) || !c.getLevel().getBlockState(target).canBeReplaced())
                    return InteractionResult.FAIL;
                DemoC4.plant(p,Vec3.atCenterOf(target),DemoC4.DEFAULT_SECONDS);
            } else return begin(p,c.getHand(),target);
            return InteractionResult.CONSUME;
        }
    }
    private InteractionResult begin(ServerPlayer p,net.minecraft.world.InteractionHand hand,BlockPos target) {
        if(p.isUsingItem() || Defuse.working(p)) return InteractionResult.CONSUME;
        var stack=p.getItemInHand(hand);
        var a=new Attempt(target,p.position());
        if(!valid(p,stack,a)) {
            a=new Attempt(p.blockPosition(),p.position());
            if(!valid(p,stack,a)) return InteractionResult.FAIL;
        }
        attempts.put(p,a);
        p.startUsingItem(hand);
        if(p.isUsingItem()) {
            ObjectiveAction.start(p);
            C4Sound.plant(p.serverLevel(),Vec3.atCenterOf(a.target));
        }
        return InteractionResult.CONSUME;
    }
    @Override public void onUseTick(Level world,LivingEntity entity,ItemStack stack,int left) {
        try(var roomBinding=Rooms.bind(entity)) {
            if(!(entity instanceof ServerPlayer p)) return;
            var a=attempts.get(p);
            if(!valid(p,stack,a)) {
                attempts.remove(p);
                p.stopUsingItem();
            } else if(left<PLANT_TICKS) {
                C4Sound.keypad(p,PLANT_TICKS-left);
            }
        }
    }
    @Override public void releaseUsing(ItemStack stack,Level world,LivingEntity entity,int left) {
        if(entity instanceof ServerPlayer p) attempts.remove(p);
    }
    @Override public ItemStack finishUsingItem(ItemStack stack,Level world,LivingEntity entity) {
        if(entity instanceof ServerPlayer p) try(var binding=Rooms.bind(p)) {
            var a=attempts.remove(p);
            if(valid(p,stack,a)) {
                DemoC4.plant(p,Vec3.atCenterOf(a.target),DemoC4.DEFAULT_SECONDS);
                return ItemStack.EMPTY;
            }
        }
        return stack;
    }
}
