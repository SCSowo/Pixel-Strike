package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class ArenaKeys {
    static final KeyMapping MENU=new KeyMapping("key.pixelstrike.menu",GLFW.GLFW_KEY_F6,"Pixel Strike");
    static final KeyMapping MANAGE=new KeyMapping("key.pixelstrike.manage",GLFW.GLFW_KEY_UNKNOWN,"Pixel Strike");
    static final KeyMapping BUY=new KeyMapping("key.pixelstrike.buy",GLFW.GLFW_KEY_B,"Pixel Strike");
    static final KeyMapping MAP=new KeyMapping("key.pixelstrike.map",GLFW.GLFW_KEY_F7,"Pixel Strike");
    @SubscribeEvent public static void register(RegisterKeyMappingsEvent e) {
        e.register(MENU);
        e.register(MANAGE);
        e.register(BUY);
        e.register(MAP);
    }
}
