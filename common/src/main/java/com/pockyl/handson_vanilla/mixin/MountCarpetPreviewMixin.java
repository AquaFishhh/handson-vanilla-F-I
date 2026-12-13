package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.LlamaDecorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.animal.horse.Llama;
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
        MountPreview.drawCarpet(llama, model, getParentModel(), pose, buffers, light, limbSwing, limbSwingAmount, ageInTicks, headYaw,
                headPitch);
    }
}
