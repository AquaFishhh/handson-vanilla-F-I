package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.DyeableHorseArmorItem;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.ItemStack;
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
        if (!horse.getArmor().isEmpty()) {
            return;
        }
        ItemStack carried = MountPreview.armorFor(horse);
        if (!(carried.getItem() instanceof HorseArmorItem armor)) {
            return;
        }
        float alpha = MountPreview.layerAlpha(horse);
        if (alpha <= 0.0F) {
            return;
        }
        getParentModel().copyPropertiesTo(model);
        model.prepareMobModel(horse, limbSwing, limbSwingAmount, partialTick);
        model.setupAnim(horse, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        float red = 1.0F;
        float green = 1.0F;
        float blue = 1.0F;
        if (armor instanceof DyeableHorseArmorItem dyed) {
            int color = dyed.getColor(carried);
            red = (color >> 16 & 255) / 255.0F;
            green = (color >> 8 & 255) / 255.0F;
            blue = (color & 255) / 255.0F;
        }
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(armor.getTexture())), light, OverlayTexture.NO_OVERLAY,
                red, green, blue, alpha);
    }
}
