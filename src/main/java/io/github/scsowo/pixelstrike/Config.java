package io.github.scsowo.pixelstrike;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = PixelStrike.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Config {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue RADIUS = BUILDER
            .comment("C4 maximum travel in blocks through open cells")
            .defineInRange("c4Radius", 40, 1, 80);
    public static final ForgeConfigSpec.IntValue PEAK = BUILDER
            .comment("C4 peak damage in Minecraft health points")
            .defineInRange("c4PeakDamage", 40, 1, 1000);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
