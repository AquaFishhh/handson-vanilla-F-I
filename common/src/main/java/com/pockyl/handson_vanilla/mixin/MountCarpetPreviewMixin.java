package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.LlamaDecorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_vanilla.client.MountPreview;

/** A llama without a carpet at the mount station: the carpet carried to it, see-through, in its colour. */
@Mixin(LlamaDecorLayer.class)
abstract class MountCarpetPreviewMixin extends RenderLayer<Llama, LlamaModel<Llama>> {
    @Shadow
    @Final
    private LlamaModel<Llama> model;

    MountCarpetPreviewMixin(RenderLayerParent<Llama, LlamaModel<Llama>> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "ILnet/minecraft/world/entity/animal/horse/Llama;FFFFFF)V", at = @At("HEAD"))
    private void handson_vanilla$carpetPreview(PoseStack pose, MultiBufferSource buffers, int light, Llama llama, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        DyeColor color = llama.getSwag() == null ? MountPreview.carpetFor(llama) : null;
        float alpha = color == null ? 0.0F : MountPreview.layerAlpha(llama);
        if (alpha <= 0.0F) {
            return;
        }
        getParentModel().copyPropertiesTo(model);
        model.setupAnim(llama, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        ResourceLocation texture = new ResourceLocation("textures/entity/llama/decor/" + color.getName() + ".png");
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(texture)), light, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, alpha);
    }
}
