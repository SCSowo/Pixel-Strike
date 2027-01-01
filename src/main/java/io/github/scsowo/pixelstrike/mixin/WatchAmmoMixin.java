package io.github.scsowo.pixelstrike.mixin;

import io.github.scsowo.pixelstrike.client.WatchAmmo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scope every substitution to WatchHud's explicit spectator pass. */
@Pseudo
@Mixin(targets="com.tacz.guns.client.gui.overlay.GunHudOverlay",remap=false)
abstract class WatchAmmoMixin implements WatchAmmo.Native {
    @Shadow private static int cacheInventoryAmmoCount;
    @Shadow private static int cacheMaxAmmoCount;

    // 1.2 checks spectator mode, 1.1.8 does not. Cover both development and SRG names.
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"),require=0)
    private boolean pixelstrike$spectator(LocalPlayer player) {
        return WatchAmmo.active()==null && player.isSpectator();
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;m_5833_()Z"),require=0)
    private boolean pixelstrike$spectatorSrg(LocalPlayer player) {
        return WatchAmmo.active()==null && player.isSpectator();
    }

    @ModifyVariable(method="render",at=@At(value="STORE",ordinal=0),ordinal=0,require=1)
    private ItemStack pixelstrike$hand(ItemStack hand) {
        var view=WatchAmmo.active();
        return view==null?hand:view.gun();
    }

    @ModifyArg(method="render",at=@At(value="INVOKE",
            target="Lcom/tacz/guns/api/item/IGun;getMainHandFireMode(Lnet/minecraft/world/entity/LivingEntity;)Lcom/tacz/guns/api/item/gun/FireMode;"),
            index=0,require=1)
    private LivingEntity pixelstrike$mode(LivingEntity player) {
        var view=WatchAmmo.active();
        return view==null?player:view.target();
    }

    @Redirect(method="render",at=@At(value="FIELD",
            target="Lcom/tacz/guns/client/gui/overlay/GunHudOverlay;cacheInventoryAmmoCount:I"),require=1)
    private int pixelstrike$reserve() {
        var view=WatchAmmo.active();
        return view==null?cacheInventoryAmmoCount:view.reserve();
    }

    @Redirect(method="render",at=@At(value="FIELD",
            target="Lcom/tacz/guns/client/gui/overlay/GunHudOverlay;cacheMaxAmmoCount:I"),require=1)
    private int pixelstrike$capacity() {
        var view=WatchAmmo.active();
        return view==null?cacheMaxAmmoCount:view.capacity();
    }

    // TaCZ reads the local inventory here and, on some versions, writes back to the gun.
    @Inject(method="handleCacheCount",at=@At("HEAD"),cancellable=true,require=1)
    private static void pixelstrike$skipLocalInventory(CallbackInfo ci) {
        if(WatchAmmo.active()!=null) ci.cancel();
    }
}
