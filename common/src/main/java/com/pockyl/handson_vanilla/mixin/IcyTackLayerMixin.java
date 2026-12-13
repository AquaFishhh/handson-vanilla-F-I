package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_vanilla.client.IcyHorses;

/**
 * Icy's Better Horses draws a horse's saddle, armour, carpet and chest as models of their own, each set up by its layer: they
 * move with the mount station's gestures as the horse does, and a saddle or armour carried to the horse is drawn by that layer
 * see-through. Its typed {@code render} keeps its name on every loader; the two selectors are Mojang's class names (Forge, and
 * any dev run) and Fabric's intermediary ones. Without the mod nothing happens.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.client.render.BhTackLayer", remap = false)
abstract class IcyTackLayerMixin {
    private static final String RENDER_MOJANG = "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILicy/betterhorses/net/entity/BhBreedHorse;FFFFFF)V";
    private static final String RENDER_INTERMEDIARY = "render(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;"
            + "ILicy/betterhorses/net/entity/BhBreedHorse;FFFFFF)V";

    @Inject(method = {RENDER_MOJANG, RENDER_INTERMEDIARY}, at = @At("HEAD"), remap = false, require = 0)
    private void handson_vanilla$preview(PoseStack pose, MultiBufferSource buffers, int light, @Coerce Entity horse, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        IcyHorses.previewLayer(this, pose, buffers, light, horse, limbSwing, limbSwingAmount, partialTick, ageInTicks, headYaw,
                headPitch);
    }

    @Inject(method = {RENDER_MOJANG, RENDER_INTERMEDIARY}, at = @At(value = "INVOKE",
            target = "Licy/betterhorses/net/client/render/BhHorseModel;setupAnim(Licy/betterhorses/net/entity/BhBreedHorse;FFFFF)V",
            shift = At.Shift.AFTER), remap = false, require = 0)
    private void handson_vanilla$pose(PoseStack pose, MultiBufferSource buffers, int light, @Coerce Entity horse, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        IcyHorses.poseLayer(this, horse, partialTick);
    }
}
