package com.pockyl.handson_vanilla.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pockyl.handson_vanilla.client.hands.StorageFaceTint;
import com.pockyl.handson_vanilla.client.hands.StorageStations;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChestRenderer.class)
abstract class StorageChestRendererMixin {
    @Unique private boolean handson_vanilla$shadeInterior;

    @WrapOperation(
            method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/ChestRenderer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;FII)V"),
            require = 1)
    private void handson_vanilla$storageChest(ChestRenderer<?> renderer, PoseStack poses, VertexConsumer consumer,
            ModelPart lid, ModelPart lock, ModelPart bottom, float angle, int light, int overlay, Operation<Void> render,
            BlockEntity chest, float partialTick, PoseStack originalPose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var state = chest.getBlockState();
        float moved = StorageStations.lidOpenness(chest.getLevel(), chest.getBlockPos(), state, angle, partialTick);
        boolean previous = handson_vanilla$shadeInterior;
        handson_vanilla$shadeInterior = StorageStations.shadesInterior(chest.getLevel(), state);
        try {
            render.call(renderer, poses, consumer, lid, lock, bottom, moved, light, overlay);
        } finally {
            handson_vanilla$shadeInterior = previous;
        }
    }

    @WrapOperation(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;FII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V", ordinal = 0),
            require = 1)
    private void handson_vanilla$shadeLid(ModelPart part, PoseStack poses, VertexConsumer consumer, int light, int overlay,
            Operation<Void> render) {
        VertexConsumer surface = handson_vanilla$shadeInterior ? StorageFaceTint.wrap(consumer, poses, part, Direction.DOWN) : consumer;
        render.call(part, poses, surface, light, overlay);
    }

    @WrapOperation(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;FII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V", ordinal = 2),
            require = 1)
    private void handson_vanilla$shadeBottom(ModelPart part, PoseStack poses, VertexConsumer consumer, int light, int overlay,
            Operation<Void> render) {
        VertexConsumer surface = handson_vanilla$shadeInterior ? StorageFaceTint.wrap(consumer, poses, part, Direction.UP) : consumer;
        render.call(part, poses, surface, light, overlay);
    }
}
