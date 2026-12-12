package com.pockyl.handson_vanilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SaddleItem;

import com.pockyl.handson_vanilla.mixin.CamelModelAccessor;
import com.pockyl.handson_vanilla.mixin.HorseModelAccessor;
import com.pockyl.handson_vanilla.mixin.ModelPartChildrenAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the animal at the mount station would wear, shown on it see-through while the player carries it: its own saddle, the
 * horse armour on the cursor, a llama's carpet of the carried colour. Drawn with the animal's own model parts and layers, so it
 * is exactly where the real one will sit. Nothing else is drawn on the animal: no slots, no squares, no icons.
 */
public final class MountPreview {
    /** How see-through the preview is when fully shown, and how fast it comes and goes (per second). */
    private static final float ALPHA = 0.7F;
    private static final float FADE = 8.0F;

    private static int entity = -1;
    private static ItemStack shown = ItemStack.EMPTY;
    private static boolean wanted;
    private static float strength;
    private static long lastNanos;

    private MountPreview() {
    }

    /**
     * The station shows {@code stack} on {@code animal} (empty or null: nothing), called every frame it is open: it fades in, or
     * out when it changes. The fade goes on here, not where it is drawn, as a layer that no longer draws (armour put on) would
     * leave it stuck.
     */
    static void show(Entity animal, ItemStack stack) {
        step();
        boolean same = animal != null && animal.getId() == entity && ItemStack.isSameItemSameTags(stack, shown);
        if (stack.isEmpty() || animal == null || !same && strength > 0.02F) {
            // Nothing to show, or another thing on the cursor: the old one goes first.
            wanted = false;
            return;
        }
        entity = animal.getId();
        shown = stack.copyWithCount(1);
        wanted = true;
    }

    /** The station is gone: nothing is shown any more. */
    static void clear() {
        wanted = false;
        strength = 0.0F;
        entity = -1;
        shown = ItemStack.EMPTY;
        lastNanos = 0L;
    }

    private static void step() {
        long now = Util.getNanos();
        float dt = lastNanos == 0L ? 0.0F : Math.min(0.1F, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        float goal = wanted ? 1.0F : 0.0F;
        strength += (goal - strength) * (1.0F - (float) Math.exp(-FADE * dt));
        if (!wanted && strength < 0.01F) {
            strength = 0.0F;
            entity = -1;
            shown = ItemStack.EMPTY;
        }
    }

    /** How strongly to draw the preview on {@code animal} now, 0 when not at all. */
    private static float alpha(Entity animal) {
        return animal.getId() == entity ? strength * ALPHA : 0.0F;
    }

    /** After the animal's own model is drawn: its saddle, see-through, when one is carried to it. */
    public static void drawSaddle(Entity animal, EntityModel<?> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers,
            int light) {
        if (animal.getId() != entity || !(shown.getItem() instanceof SaddleItem)) {
            return;
        }
        float alpha = alpha(animal);
        if (alpha <= 0.0F) {
            return;
        }
        ModelPart[] saddle;
        List<ModelPart> roots;
        if (model instanceof HorseModel<?> horse) {
            HorseModelAccessor parts = (HorseModelAccessor) horse;
            saddle = parts.handson_vanilla$saddleParts();
            roots = List.of(parts.handson_vanilla$body(), parts.handson_vanilla$headParts());
        } else if (model instanceof CamelModel<?> camel) {
            saddle = ((CamelModelAccessor) camel).handson_vanilla$saddleParts();
            roots = List.of(camel.root());
        } else {
            return;
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucent(texture));
        for (ModelPart part : saddle) {
            List<ModelPart> path = pathTo(roots, part);
            if (path == null) {
                continue;
            }
            pose.pushPose();
            for (int i = 0; i < path.size() - 1; i++) {
                path.get(i).translateAndRotate(pose);
            }
            boolean visible = part.visible;
            part.visible = true;
            part.render(pose, buffer, light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            part.visible = visible;
            pose.popPose();
        }
    }

    /** The horse armour carried to {@code animal}, or empty. */
    public static ItemStack armorFor(Entity animal) {
        return animal.getId() == entity && shown.getItem() instanceof net.minecraft.world.item.HorseArmorItem ? shown : ItemStack.EMPTY;
    }

    /** The carpet's colour carried to {@code animal}, or null. */
    public static DyeColor carpetFor(Entity animal) {
        if (animal.getId() != entity || !(shown.getItem() instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock carpet)) {
            return null;
        }
        return carpet.getColor();
    }

    /** How strongly a layer's preview (armour, carpet) is drawn on {@code animal} now. */
    public static float layerAlpha(Entity animal) {
        return alpha(animal);
    }

    /** The parts from one of {@code roots} down to {@code target}, both ends included, or null. */
    private static List<ModelPart> pathTo(List<ModelPart> roots, ModelPart target) {
        for (ModelPart root : roots) {
            List<ModelPart> path = new ArrayList<>();
            if (find(root, target, path, 0)) {
                return path;
            }
        }
        return null;
    }

    private static boolean find(ModelPart at, ModelPart target, List<ModelPart> path, int depth) {
        path.add(at);
        if (at == target) {
            return true;
        }
        if (depth < 8) {
            Map<String, ModelPart> children = ((ModelPartChildrenAccessor) (Object) at).handson_vanilla$children();
            for (ModelPart child : children.values()) {
                if (find(child, target, path, depth + 1)) {
                    return true;
                }
            }
        }
        path.remove(path.size() - 1);
        return false;
    }

    /** Whether {@code stack} is something the mount station previews: a saddle, horse armour or a carpet. */
    static boolean previewed(ItemStack stack) {
        return stack.is(Items.SADDLE) || stack.getItem() instanceof net.minecraft.world.item.HorseArmorItem
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem block
                && block.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock;
    }
}
