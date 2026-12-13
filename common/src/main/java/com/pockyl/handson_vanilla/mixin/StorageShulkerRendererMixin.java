package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pockyl.handson_vanilla.HandsOnVanilla;
import com.pockyl.handson_vanilla.client.hands.StorageStations;
import net.minecraft.client.model.ShulkerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.EnumSet;
import java.util.Set;

@Mixin(ShulkerBoxRenderer.class)
abstract class StorageShulkerRendererMixin {
    @Unique private ModelPart handson_vanilla$openBase;
    @Unique private ModelPart handson_vanilla$lidLiner;

    @Redirect(method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;getProgress(F)F"), require = 2)
    private float handson_vanilla$followGrip(ShulkerBoxBlockEntity box, float partialTick) {
        return StorageStations.lidOpenness(box.getLevel(), box.getBlockPos(), box.getBlockState(), box.getProgress(partialTick), partialTick);
    }

    @Redirect(method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ShulkerModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
            require = 1)
    private void handson_vanilla$openShell(ShulkerModel<?> model, PoseStack poses, VertexConsumer consumer, int light, int overlay,
            ShulkerBoxBlockEntity box, float partialTick, PoseStack originalPose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!StorageStations.drawsInterior(box.getLevel(), box.getBlockPos(), box.getBlockState())) {
            model.renderToBuffer(poses, consumer, light, overlay);
            return;
        }
        if (handson_vanilla$openBase == null) {
            var faces = EnumSet.allOf(Direction.class);
            // The renderer flips the model's Y axis into world space.
            faces.remove(Direction.DOWN);
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 28)
                    .addBox(-8, -8, -8, 16, 8, 16, faces), PartPose.offset(0, 24, 0));
            handson_vanilla$openBase = LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("base");
            MeshDefinition lining = new MeshDefinition();
            lining.getRoot().addOrReplaceChild("liner", CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-7, -3.96F, -7, 14, 0.015F, 14, Set.of(Direction.UP)), PartPose.ZERO);
            handson_vanilla$lidLiner = LayerDefinition.create(lining, 32, 32).bakeRoot().getChild("liner");
        }
        handson_vanilla$openBase.render(poses, consumer, light, overlay);
        model.getLid().render(poses, consumer, light, overlay);
        handson_vanilla$lidLiner.copyFrom(model.getLid());
        handson_vanilla$lidLiner.render(poses,
                buffers.getBuffer(RenderType.entityCutout(HandsOnVanilla.id("textures/block/storage/shulker_wall.png"))), light, overlay);
    }
}
