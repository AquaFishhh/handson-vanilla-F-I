package com.pockyl.handson_vanilla.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Shades one face of a vanilla model part while keeping its geometry, texture coordinates and light. */
public record StorageFaceTint(VertexConsumer delegate, Vector3f inward) implements VertexConsumer {
    private static final int SHADE = 56;

    public static VertexConsumer wrap(VertexConsumer delegate, PoseStack poses, ModelPart part, Direction face) {
        poses.pushPose();
        Vector3f normal;
        try {
            part.translateAndRotate(poses);
            normal = poses.last().transformNormal(face.getStepX(), face.getStepY(), face.getStepZ(), new Vector3f()).normalize();
        } finally {
            poses.popPose();
        }
        return new StorageFaceTint(delegate, normal);
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
            float nx, float ny, float nz) {
        if (inward.dot(nx, ny, nz) > 0.995F) {
            int red = (color >>> 16 & 255) * SHADE / 255;
            int green = (color >>> 8 & 255) * SHADE / 255;
            int blue = (color & 255) * SHADE / 255;
            color = color & 0xFF000000 | red << 16 | green << 8 | blue;
        }
        delegate.addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        delegate.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        delegate.setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        delegate.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        delegate.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        delegate.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        delegate.setNormal(x, y, z);
        return this;
    }
}
