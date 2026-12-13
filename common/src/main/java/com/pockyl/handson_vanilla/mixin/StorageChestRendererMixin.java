package com.pockyl.handson_vanilla.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.handson_vanilla.client.hands.StorageStations;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.EnumSet;

@Mixin(ChestRenderer.class)
abstract class StorageChestRendererMixin {
    @Unique private ModelPart handson_vanilla$singleBase;
    @Unique private ModelPart handson_vanilla$leftBase;
    @Unique private ModelPart handson_vanilla$rightBase;

    @ModifyArgs(
            method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/ChestRenderer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;FII)V"),
            require = 1)
    private void handson_vanilla$storageChest(Args args, BlockEntity chest, float partialTick,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        var state = chest.getBlockState();
        args.set(5, StorageStations.lidOpenness(chest.getLevel(), chest.getBlockPos(), state, args.get(5), partialTick));
        if (!StorageStations.drawsInterior(chest.getLevel(), chest.getBlockPos(), state)) {
            return;
        }
        ChestType type = state.getOptionalValue(ChestBlock.TYPE).orElse(ChestType.SINGLE);
        if (handson_vanilla$singleBase == null) {
            handson_vanilla$singleBase = handson_vanilla$openBase(1, 14);
            handson_vanilla$leftBase = handson_vanilla$openBase(0, 15);
            handson_vanilla$rightBase = handson_vanilla$openBase(1, 15);
        }
        args.set(4, switch (type) {
            case LEFT -> handson_vanilla$leftBase;
            case RIGHT -> handson_vanilla$rightBase;
            case SINGLE -> handson_vanilla$singleBase;
        });
    }

    @Unique
    private static ModelPart handson_vanilla$openBase(float x, float width) {
        var faces = EnumSet.allOf(Direction.class);
        faces.remove(Direction.UP);
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("bottom", CubeListBuilder.create().texOffs(0, 19)
                .addBox(x, 0, 1, width, 10, 14, faces), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("bottom");
    }
}
