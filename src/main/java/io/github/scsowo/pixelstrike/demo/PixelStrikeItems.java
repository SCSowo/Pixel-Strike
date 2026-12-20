package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 物品注册。
 *
 * <p>C4 暂时用红石块的外观，逻辑在 {@link C4Item}。</p>
 */
public final class PixelStrikeItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, PixelStrike.MOD_ID);

    public static final RegistryObject<Item> C4 =
            ITEMS.register("c4", () -> new C4Item(new Item.Properties().stacksTo(1)));

    static { UtilityItem.register(); }

    private PixelStrikeItems() {
    }
}
