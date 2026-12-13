package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.handson_vanilla.client.HeldWrittenBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class HeldBookRenderMixin {
    // Both Vivecraft's controller renderer and the player model hand layer draw held items here.
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true, require = 1)
    private void handson_vanilla$renderTrackedItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity == null || entity != Minecraft.getInstance().player || stack.isEmpty()) {
            return;
        }
        HumanoidArm arm = switch (context) {
            case FIRST_PERSON_LEFT_HAND, THIRD_PERSON_LEFT_HAND -> HumanoidArm.LEFT;
            case FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_RIGHT_HAND -> HumanoidArm.RIGHT;
            default -> null;
        };
        if (arm != null) {
            InteractionHand hand = arm == entity.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (HeldWrittenBook.replaces(stack, hand)) {
                ci.cancel();
            }
        }
    }
}
