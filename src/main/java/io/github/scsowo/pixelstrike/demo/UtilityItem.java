package io.github.scsowo.pixelstrike.demo;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.RegistryObject;

public final class UtilityItem extends Item {
    public enum Kind {
        FLASH("flashbang","闪光弹",200,28,5,.28),
        SMOKE("smoke_grenade","烟雾弹",300,85,4,.19),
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

        static boolean reserved(String key) {
            for(var kind:values()) if(kind.key.equals(key)) return true;
            return false;
        }
    }

    static void register() {
        for(var kind:Kind.values())
            kind.entry=PixelStrikeItems.ITEMS.register(kind.key,()->new UtilityItem(kind));
    }

    public final Kind kind;
    private UtilityItem(Kind kind) {
        super(new Properties().stacksTo(1));
        this.kind=kind;
    }

    @Override public Component getName(ItemStack stack) {
        return Component.translatableWithFallback(getDescriptionId(),kind.fallback);
    }

    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(io.github.scsowo.pixelstrike.client.ThrowInput.INSTANCE);
    }

    public String request(ThrowPower power) {
        return kind.key+":"+power.name();
    }

    public static void release(ServerPlayer p,int slot,String request) {
        var stack=p.getMainHandItem();
        if(slot!=p.getInventory().selected || !(stack.getItem() instanceof UtilityItem item)
                || !Shop.issued(stack) || Shop.stale(stack) || p.getCooldowns().isOnCooldown(item)
                || p.isUsingItem() || Defuse.working(p) || p.containerMenu!=p.inventoryMenu) return;
        for(var power:ThrowPower.values()) {
            if(!item.request(power).equals(request)) continue;
            if(!RoundUtility.launch(p,item.kind,power)) return;
            Shop.used(stack);
            stack.shrink(1);
            p.inventoryMenu.broadcastChanges();
            for(var other:Kind.values()) p.getCooldowns().addCooldown(other.entry.get(),10);
            p.swing(InteractionHand.MAIN_HAND,true);
            return;
        }
    }
}
