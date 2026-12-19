package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Guards;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="pixelstrike",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class BotRenderer extends MobRenderer<Guards.Guard,PlayerModel<Guards.Guard>> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Guards.TYPE.get(),BotRenderer::new);
    }
    private BotRenderer(EntityRendererProvider.Context ctx) {
        super(ctx,new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER),false),.5f);
        model.setAllVisible(true);
        model.rightArmPose=HumanoidModel.ArmPose.CROSSBOW_HOLD;
        addLayer(new ItemInHandLayer<>(this,ctx.getItemInHandRenderer()));
        addLayer(new HumanoidArmorLayer<>(this,new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),ctx.getModelManager()));
    }
    @Override protected boolean shouldShowName(Guards.Guard bot) {return false;}
    @Override public ResourceLocation getTextureLocation(Guards.Guard bot) {
        return DefaultPlayerSkin.getDefaultSkin(bot.getUUID());
    }
}
