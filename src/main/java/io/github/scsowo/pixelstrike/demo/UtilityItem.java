package io.github.scsowo.pixelstrike.demo;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

public final class UtilityItem extends Item {
    public enum Kind {
        FLASH("flashbang","闪光弹",200,28,5,.28),
        SMOKE("smoke_grenade","烟雾弹",300,45,4,.19),
        FIRE("molotov","燃烧瓶",400,50,4,.25),
        HE("he_grenade","手雷",300,32,8,.92);

        public final String key;
        final String fallback;
        final int price,fuse;
        final double radius,force;
        private RegistryObject<Item> entry;

        Kind(String key,String fallback,int price,int fuse,double radius,double force) {
            this.key=key;
            this.fallback=fallback;
            this.price=price;
            this.fuse=fuse;
            this.radius=radius;
            this.force=force;
        }
        public ItemStack stack() { return new ItemStack(entry.get()); }
    }

    static boolean reserved(String key) {
        for(var kind:Kind.values()) if(kind.key.equals(key)) return true;
        return false;
    }

    static void register() {
        for(var kind:Kind.values())
            kind.entry=PixelStrikeItems.ITEMS.register(kind.key,()->new UtilityItem(kind));
    }

    final Kind kind;
    private UtilityItem(Kind kind) {
        super(new Properties().stacksTo(1));
        this.kind=kind;
    }

    @Override public Component getName(ItemStack stack) {
        return Component.translatableWithFallback(getDescriptionId(),kind.fallback);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(player instanceof ServerPlayer p) {
            if(!Shop.issued(stack) || Shop.stale(stack) || !RoundUtility.launch(p,kind))
                return InteractionResultHolder.fail(stack);
            Shop.used(stack);
            stack.shrink(1);
            for(var other:Kind.values()) p.getCooldowns().addCooldown(other.entry.get(),10);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}
