package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Guards;
import io.github.scsowo.pixelstrike.demo.BotRoster;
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
    private static final ResourceLocation[] SKINS=new ResourceLocation[BotRoster.STYLES.size()*2];
    static {
        for(int i=0;i<SKINS.length;i++) {
            String team=i%2==0?"ct":"t";
            SKINS[i]=ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/entity/bot/"+team+"_"+BotRoster.STYLES.get(i/2)+".png");
        }
    }
    static ResourceLocation skin(byte code,java.util.UUID id) {
        int style=Math.abs((int)code)-1;
        return style<0 || style>=BotRoster.STYLES.size()?DefaultPlayerSkin.getDefaultSkin(id):SKINS[2*style+(code>0?1:0)];
    }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Guards.TYPE.get(),BotRenderer::new);
    }
    private BotRenderer(EntityRendererProvider.Context ctx) {
        super(ctx,new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM),true),.5f);
        model.setAllVisible(true);
        model.rightArmPose=HumanoidModel.ArmPose.CROSSBOW_HOLD;
        addLayer(new ItemInHandLayer<>(this,ctx.getItemInHandRenderer()));
        // Guards keep their server-side vest. Only the held item overlays the uniform.
    }
    @Override protected boolean shouldShowName(Guards.Guard bot) {return false;}
    @Override public ResourceLocation getTextureLocation(Guards.Guard bot) {
        return skin(bot.skin(),bot.getUUID());
    }
}
