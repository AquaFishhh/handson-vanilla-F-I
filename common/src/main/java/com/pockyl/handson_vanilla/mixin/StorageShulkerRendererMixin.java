package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pockyl.handson_vanilla.client.hands.StorageFaceTint;
import com.pockyl.handson_vanilla.client.hands.StorageStations;
import net.minecraft.client.model.ShulkerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ShulkerBoxRenderer.class)
abstract class StorageShulkerRendererMixin {
    @Redirect(method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;getProgress(F)F"), require = 2)
    private float handson_vanilla$followGrip(ShulkerBoxBlockEntity box, float partialTick) {
        return StorageStations.lidOpenness(box.getLevel(), box.getBlockPos(), box.getBlockState(), box.getProgress(partialTick), partialTick);
    }

    @Redirect(method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ShulkerModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
            require = 1)
    private void handson_vanilla$shadeShell(ShulkerModel<?> model, PoseStack poses, VertexConsumer consumer, int light, int overlay,
            ShulkerBoxBlockEntity box, float partialTick, PoseStack originalPose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!StorageStations.shadesInterior(box.getLevel(), box.getBlockState())) {
            model.renderToBuffer(poses, consumer, light, overlay);
            return;
        }
        for (ModelPart part : model.parts()) {
            // The renderer flips the model's Y axis into world space.
            Direction side = part == model.getLid() ? Direction.UP : Direction.DOWN;
            part.render(poses, StorageFaceTint.wrap(consumer, poses, part, side), light, overlay);
        }
    }
}
