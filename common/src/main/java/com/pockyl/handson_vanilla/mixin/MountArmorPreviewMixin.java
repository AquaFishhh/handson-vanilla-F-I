package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_vanilla.client.MountPreview;

/** A horse without armour at the mount station: the armour carried to it, see-through, drawn as the game draws it on. */
@Mixin(HorseArmorLayer.class)
abstract class MountArmorPreviewMixin extends RenderLayer<Horse, HorseModel<Horse>> {
    @Shadow
    @Final
    private HorseModel<Horse> model;

    MountArmorPreviewMixin(RenderLayerParent<Horse, HorseModel<Horse>> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "ILnet/minecraft/world/entity/animal/horse/Horse;FFFFFF)V", at = @At("HEAD"))
    private void handson_vanilla$armorPreview(PoseStack pose, MultiBufferSource buffers, int light, Horse horse, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        MountPreview.drawArmor(horse, model, getParentModel(), pose, buffers, light, limbSwing, limbSwingAmount, partialTick, ageInTicks,
                headYaw, headPitch);
    }
}
