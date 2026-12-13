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
import net.minecraft.tags.ItemTags;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.SaddleItem;

import com.pockyl.handson_vanilla.HandsOnVanilla;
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
    private static final String SADDLE = "saddle";
    private static final String ARMOR = "armour";
    private static final String CARPET = "carpet";
    /** Previews that failed on another mod's model or layer: not drawn again this game. */
    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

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
        boolean same = animal != null && animal.getId() == entity && ItemStack.isSameItemSameComponents(stack, shown);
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

    /** What the preview shows on {@code animal} now, empty when nothing. */
    static ItemStack shownOn(Entity animal) {
        return animal.getId() == entity ? shown : ItemStack.EMPTY;
    }

    /** How strongly to draw the preview on {@code animal} now (another mod's layers draw it), 0 when not at all. */
    static float alphaOn(Entity animal) {
        return alpha(animal);
    }

    /** How strongly to draw the preview on {@code animal} now, 0 when not at all. */
    private static float alpha(Entity animal) {
        return animal.getId() == entity ? strength * ALPHA : 0.0F;
    }

    /**
     * After the animal's own model is drawn: its saddle, see-through, when one is carried to it. Only on the game's own model
     * classes, from the saddle parts as the game hangs them; another mod's model or parts draw no preview.
     */
    public static void drawSaddle(Entity animal, EntityModel<?> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers,
            int light) {
        boolean saddled = shown.getItem() instanceof SaddleItem || IcyHorses.isUpgradedSaddle(shown);
        if (animal.getId() != entity || !saddled || FAILED.contains(SADDLE)) {
            return;
        }
        float alpha = alpha(animal);
        if (alpha <= 0.0F) {
            return;
        }
        int depth = 0;
        try {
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
            int drawn = 0;
            for (ModelPart part : saddle == null ? new ModelPart[0] : saddle) {
                List<ModelPart> path = part == null ? null : pathTo(roots, part);
                if (path == null) {
                    continue;
                }
                pose.pushPose();
                depth++;
                for (int i = 0; i < path.size() - 1; i++) {
                    path.get(i).translateAndRotate(pose);
                }
                boolean visible = part.visible;
                part.visible = true;
                try {
                    part.render(pose, buffer, light, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F));
                } finally {
                    part.visible = visible;
                }
                pose.popPose();
                depth--;
                drawn++;
            }
            if (drawn == 0) {
                // A model mod rebuilt the animal without the game's saddle parts where the game hangs them.
                fail(SADDLE, "the model of " + animal.getType().toShortString() + " has no saddle parts of the game's", null);
            }
        } catch (RuntimeException | LinkageError e) {
            fail(SADDLE, "drawing it on " + animal.getType().toShortString() + "'s model failed", e);
        } finally {
            for (; depth > 0; depth--) {
                pose.popPose();
            }
        }
    }

    /**
     * At the head of the game's horse armour layer, whose own {@code model} it draws with: the armour carried to a horse without
     * any, see-through, dyed as the game dyes it.
     */
    public static <T extends net.minecraft.world.entity.animal.horse.AbstractHorse> void drawArmor(T horse, HorseModel<T> model, EntityModel<T> parent,
            PoseStack pose, MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
            float headYaw, float headPitch) {
        if (horse.isWearingBodyArmor() || FAILED.contains(ARMOR)) {
            return;
        }
        ItemStack carried = armorFor(horse);
        if (!(carried.getItem() instanceof AnimalArmorItem armor)) {
            return;
        }
        float alpha = alpha(horse);
        if (alpha <= 0.0F) {
            return;
        }
        try {
            parent.copyPropertiesTo(model);
            model.prepareMobModel(horse, limbSwing, limbSwingAmount, partialTick);
            model.setupAnim(horse, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
            // Dyed as the game's armour layer dyes it (leather's default brown when undyed), at the preview's strength.
            int color = carried.is(ItemTags.DYEABLE) ? DyedItemColor.getOrDefault(carried, -6265536) : -1;
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(armor.getTexture())), light, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.color(Math.round(alpha * 255.0F), color));
        } catch (RuntimeException | LinkageError e) {
            fail(ARMOR, "drawing it on the horse armour layer's model failed", e);
        }
    }

    /**
     * At the head of the game's llama carpet layer, whose own {@code model} it draws with: the carpet carried to a llama without
     * one, see-through, in its colour.
     */
    public static <T extends net.minecraft.world.entity.LivingEntity> void drawCarpet(T llama, EntityModel<T> model, EntityModel<T> parent,
            PoseStack pose, MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
            float headPitch) {
        if (!(llama instanceof net.minecraft.world.entity.animal.horse.Llama animal) || animal.getSwag() != null || FAILED.contains(CARPET)) {
            return;
        }
        DyeColor color = carpetFor(animal);
        float alpha = color == null ? 0.0F : alpha(animal);
        if (alpha <= 0.0F) {
            return;
        }
        try {
            parent.copyPropertiesTo(model);
            model.setupAnim(llama, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
            ResourceLocation texture = ResourceLocation.withDefaultNamespace("textures/entity/llama/decor/" + color.getName() + ".png");
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(texture)), light, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F));
        } catch (RuntimeException | LinkageError e) {
            fail(CARPET, "drawing it on the llama carpet layer's model failed", e);
        }
    }

    /**
     * One preview cannot be drawn on what another mod made of the animal's model or layer: it is off until the game restarts,
     * said once in the log; the station goes on without it (the item still goes on by a click on the body).
     */
    private static void fail(String what, String why, Throwable e) {
        if (FAILED.add(what)) {
            if (e == null) {
                HandsOnVanilla.LOGGER.warn("The mount station's see-through {} is off: {}", what, why);
            } else {
                HandsOnVanilla.LOGGER.warn("The mount station's see-through {} is off: {}", what, why, e);
            }
        }
    }

    /** The horse armour carried to {@code animal}, or empty. */
    static ItemStack armorFor(Entity animal) {
        return animal.getId() == entity && isHorseArmor(shown) ? shown : ItemStack.EMPTY;
    }

    /** Horse armour: the game's animal armour a horse wears (a wolf's is the same kind of item, for another body). */
    static boolean isHorseArmor(ItemStack stack) {
        return stack.getItem() instanceof AnimalArmorItem armor && armor.getBodyType() == AnimalArmorItem.BodyType.EQUESTRIAN;
    }

    /** The carpet's colour carried to {@code animal}, or null. */
    static DyeColor carpetFor(Entity animal) {
        if (animal.getId() != entity || !(shown.getItem() instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock carpet)) {
            return null;
        }
        return carpet.getColor();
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
        return stack.is(Items.SADDLE) || IcyHorses.isUpgradedSaddle(stack) || isHorseArmor(stack)
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem block
                && block.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock;
    }
}
