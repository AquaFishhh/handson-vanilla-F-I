package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_vanilla.client.MountPreview;

/** Right after an animal's own model: the saddle carried to it at the mount station, see-through, where it will sit. */
@Mixin(LivingEntityRenderer.class)
abstract class MountSaddlePreviewMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow
    protected M model;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V", shift = At.Shift.AFTER))
    private void handson_vanilla$saddlePreview(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci) {
        if (entity instanceof net.minecraft.world.entity.animal.horse.AbstractHorse
                || entity instanceof net.minecraft.world.entity.animal.camel.Camel) {
            ResourceLocation texture = ((LivingEntityRenderer<T, M>) (Object) this).getTextureLocation(entity);
            MountPreview.drawSaddle(entity, model, texture, pose, buffers, light);
        }
    }
}
