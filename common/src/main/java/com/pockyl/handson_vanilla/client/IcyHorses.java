package com.pockyl.handson_vanilla.client;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.Container;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_vanilla.HandsOnVanilla;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Icy's Better Horses at the mount station, read through its own methods when it is installed (no build dependency). It turns
 * the game's horses into breeds of its own (kinds under its namespace, all of them the game's {@code Horse}), and adds to the
 * animal's inventory menu five gear places and a banner's, which the station shows as other mods' places, and a storage grid of
 * its own, which stays with the game's screen as the chest does. What its screen writes about the horse (speed, jump, bond)
 * becomes the head's tooltip at the station, in its own words, shown when its screen shows it: with its upgraded saddle on.
 * Its saddle, armour and the rest are models of their own, drawn by its layers: they move with the station's gestures
 * ({@link #poseLayer}), and a saddle or armour carried to the horse is drawn see-through by the layer that will draw it
 * ({@link #previewLayer}); its fading of a ridden horse is off for the horse at the station ({@link #atStation}).
 */
public final class IcyHorses {
    /** The namespace its breeds are registered under. */
    static final String NAMESPACE = "icys-better-horses";
    /** Its bond star's colours on the screen: gold from 100, silver from 40, bronze below. */
    private static final int BOND_GOLD = 0xFFD75A;
    private static final int BOND_SILVER = 0xC9D6EE;
    private static final int BOND_BRONZE = 0xE08A45;

    private static final Class<?> LAYOUT;
    private static final MethodHandle CHEST_START;
    private static final MethodHandle HAS_STORAGE;
    private static final MethodHandle UPGRADED;
    private static final MethodHandle DATA_OF;
    private static final MethodHandle BOND;
    private static final MethodHandle JUMP_BLOCKS;
    /** Its layers' texture for a horse (null: the layer draws nothing), its translucency for the layers drawn now. */
    private static final java.lang.reflect.Field TEXTURE_GETTER;
    /** Its layers' own models, a grown horse's and a foal's. */
    private static final java.lang.reflect.Field ADULT_MODEL;
    private static final java.lang.reflect.Field BABY_MODEL;
    private static final MethodHandle PUSH_OPACITY;
    private static final MethodHandle CURRENT_OPACITY;
    /**
     * What its saddle layer reads on this client for the upgraded saddle, synced from the server: a synced value of the horse's
     * (Fabric) or an attachment of it (NeoForge); null when neither is found (an upgraded saddle is then previewed as a plain one).
     * The armour its layers draw is the game's body armour ({@link MobBodyArmorAccessor}).
     */
    private static final UpgradedFlag UPGRADED_FLAG;
    /** The game's flag of a saddled animal. */
    private static final int SADDLED = 4;
    /** The animal the mount station is open at, or null. */
    private static Entity worked;
    /** A preview being drawn: its own layer call comes back here. */
    private static boolean previewing;
    private static boolean previewFailed;

    static {
        Class<?> layout = null;
        MethodHandle chestStart = null;
        MethodHandle hasStorage = null;
        MethodHandle upgraded = null;
        MethodHandle dataOf = null;
        MethodHandle bond = null;
        MethodHandle jumpBlocks = null;
        java.lang.reflect.Field textureGetter = null;
        java.lang.reflect.Field adultModel = null;
        java.lang.reflect.Field babyModel = null;
        MethodHandle pushOpacity = null;
        MethodHandle currentOpacity = null;
        UpgradedFlag upgradedFlag = null;
        try {
            ClassLoader loader = IcyHorses.class.getClassLoader();
            layout = Class.forName("icy.betterhorses.net.HorseInventoryLayoutAccess", false, loader);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            chestStart = lookup.findVirtual(layout, "bh_getChestStartIndex", MethodType.methodType(int.class));
            hasStorage = lookup.findVirtual(layout, "bh_hasChestStorageLayout", MethodType.methodType(boolean.class));
            upgraded = lookup.findVirtual(layout, "bh_hasUpgradedSaddleLayout", MethodType.methodType(boolean.class));
            Class<?> data = Class.forName("icy.betterhorses.net.IHorseData", false, loader);
            dataOf = lookup.findStatic(data, "of", MethodType.methodType(data, AbstractHorse.class));
            bond = lookup.findVirtual(data, "bh_getBond", MethodType.methodType(int.class));
            Class<?> jump = Class.forName("icy.betterhorses.net.BhJumpHeight", false, loader);
            jumpBlocks = lookup.findStatic(jump, "blocks", MethodType.methodType(double.class, double.class));
            try {
                Class<?> tack = Class.forName("icy.betterhorses.net.client.render.BhTackLayer", false, loader);
                textureGetter = tack.getDeclaredField("textureGetter");
                textureGetter.setAccessible(true);
                adultModel = tack.getDeclaredField("adultModel");
                adultModel.setAccessible(true);
                babyModel = tack.getDeclaredField("babyModel");
                babyModel.setAccessible(true);
                Class<?> visibility = Class.forName("icy.betterhorses.net.client.render.BhMountedHorseVisibility", false, loader);
                pushOpacity = lookup.findStatic(visibility, "pushOpacity", MethodType.methodType(void.class, float.class));
                currentOpacity = lookup.findStatic(visibility, "currentOpacity", MethodType.methodType(float.class));
                upgradedFlag = upgradedFlag(loader);
            } catch (ClassNotFoundException serverSide) {
                // No client classes (a dedicated server): nothing is drawn there.
            }
        } catch (ClassNotFoundException absent) {
            layout = null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError changed) {
            // Installed, but its methods changed: its menus are then judged as any other mod's (the game's screen opens).
            HandsOnVanilla.LOGGER.warn("Icy's Better Horses is installed but not as the mount station knows it: its horses open "
                    + "the game's screen", changed);
            layout = null;
        }
        LAYOUT = layout;
        CHEST_START = chestStart;
        HAS_STORAGE = hasStorage;
        UPGRADED = upgraded;
        DATA_OF = dataOf;
        BOND = bond;
        JUMP_BLOCKS = jumpBlocks;
        TEXTURE_GETTER = textureGetter;
        ADULT_MODEL = adultModel;
        BABY_MODEL = babyModel;
        PUSH_OPACITY = pushOpacity;
        CURRENT_OPACITY = currentOpacity;
        UPGRADED_FLAG = upgradedFlag;
    }

    /** Its upgraded saddle's flag on this client, read and set for a moment while a preview is drawn. */
    private interface UpgradedFlag {
        boolean get(AbstractHorse horse) throws Throwable;

        void set(AbstractHorse horse, boolean upgraded) throws Throwable;
    }

    @SuppressWarnings("unchecked")
    private static UpgradedFlag upgradedFlag(ClassLoader loader) {
        try {
            // Fabric: a synced value its mixin adds to the game's horse.
            java.lang.reflect.Field field = AbstractHorse.class.getDeclaredField("bh_DATA_UPGRADED_SADDLE");
            field.setAccessible(true);
            EntityDataAccessor<Boolean> accessor = (EntityDataAccessor<Boolean>) field.get(null);
            return new UpgradedFlag() {
                @Override
                public boolean get(AbstractHorse horse) {
                    return horse.getEntityData().get(accessor);
                }

                @Override
                public void set(AbstractHorse horse, boolean upgraded) {
                    horse.getEntityData().set(accessor, upgraded);
                }
            };
        } catch (ReflectiveOperationException | RuntimeException notFabric) {
            // NeoForge keeps it in an attachment.
        }
        try {
            java.lang.reflect.Field field = Class.forName("icy.betterhorses.net.BhHorseAttachments", false, loader)
                    .getField("UPGRADED_SADDLE");
            Object type = field.get(null);
            MethodHandle get = MethodHandles.publicLookup().unreflect(Entity.class.getMethod("getData", field.getType()));
            MethodHandle set = MethodHandles.publicLookup().unreflect(Entity.class.getMethod("setData", field.getType(), Object.class));
            return new UpgradedFlag() {
                @Override
                public boolean get(AbstractHorse horse) throws Throwable {
                    return Boolean.TRUE.equals(get.invoke((Entity) horse, type));
                }

                @Override
                public void set(AbstractHorse horse, boolean upgraded) throws Throwable {
                    Object ignored = set.invoke((Entity) horse, type, (Object) upgraded);
                }
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            HandsOnVanilla.LOGGER.warn("Icy's Better Horses keeps its upgraded saddle where the mount station does not look: a carried "
                    + "upgraded saddle is previewed as a plain one", e);
            return null;
        }
    }

    private IcyHorses() {
    }

    /** Whether Icy's Better Horses is installed and known to the station. */
    public static boolean present() {
        return LAYOUT != null;
    }

    /** Whether {@code kind} is one of its breeds (any of its kinds: the station's own check keeps only grown horses). */
    public static boolean isBreed(EntityType<?> kind) {
        return present() && NAMESPACE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(kind).getNamespace());
    }

    /** Its upgraded saddle, which goes where a saddle does. */
    static boolean isUpgradedSaddle(ItemStack stack) {
        net.minecraft.resources.ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return present() && NAMESPACE.equals(key.getNamespace()) && "upgraded_saddle".equals(key.getPath());
    }

    /** The mount station is open at {@code animal} now (null: closed). */
    static void working(Entity animal) {
        worked = animal;
    }

    /** Whether the mount station is open at {@code horse}: its fading of a ridden horse stays off for it. */
    public static boolean atStation(Entity horse) {
        return horse != null && horse == worked;
    }

    /**
     * One of its layers has just set its model up for {@code horse}: the model moves with the gesture the station plays, as the
     * horse's own model does.
     */
    public static void poseLayer(Object layer, Entity horse, float partialTick) {
        // Any horse playing a gesture, so the players around see its saddle move with it too (nothing happens otherwise).
        if (ADULT_MODEL == null || !(horse instanceof AbstractHorse animal)) {
            return;
        }
        try {
            Object model = (animal.isBaby() ? BABY_MODEL : ADULT_MODEL).get(layer);
            if (model instanceof net.minecraft.client.model.EntityModel<?> drawn) {
                com.pockyl.diegesis.api.client.DiegesisClient.poseEntityLayer(horse, drawn, partialTick);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // A layer without its model at hand keeps its own pose.
        }
    }

    /**
     * Before one of its layers draws {@code horse}: when the station shows a saddle or armour on it that this layer would draw
     * (it draws nothing now, and would with that thing on), the layer draws once more see-through as if it were on. What it reads
     * is set on this client for that moment only and put back at once.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void previewLayer(Object layer, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, Entity entity, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float headYaw, float headPitch) {
        if (previewing || previewFailed || TEXTURE_GETTER == null || !(entity instanceof AbstractHorse horse) || entity != worked) {
            return;
        }
        ItemStack stack = MountPreview.shownOn(entity);
        float alpha = MountPreview.alphaOn(entity);
        boolean saddle = stack.is(net.minecraft.world.item.Items.SADDLE) || isUpgradedSaddle(stack);
        boolean armour = MountPreview.isHorseArmor(stack);
        if (alpha <= 0.0F || !saddle && !armour) {
            return;
        }
        previewing = true;
        try {
            java.util.function.Function getter = (java.util.function.Function) TEXTURE_GETTER.get(layer);
            if (getter.apply(horse) != null) {
                return;
            }
            com.pockyl.handson_vanilla.mixin.AbstractHorseInvoker flags = (com.pockyl.handson_vanilla.mixin.AbstractHorseInvoker) horse;
            com.pockyl.handson_vanilla.mixin.MobBodyArmorAccessor body = (com.pockyl.handson_vanilla.mixin.MobBodyArmorAccessor) horse;
            boolean wasSaddled = flags.handson_vanilla$getFlag(SADDLED);
            Boolean wasUpgraded = UPGRADED_FLAG == null ? null : UPGRADED_FLAG.get(horse);
            ItemStack wasWorn = body.handson_vanilla$bodyArmor();
            try {
                if (saddle) {
                    flags.handson_vanilla$setFlag(SADDLED, true);
                    if (UPGRADED_FLAG != null) {
                        UPGRADED_FLAG.set(horse, isUpgradedSaddle(stack));
                    }
                } else {
                    body.handson_vanilla$setBodyArmor(stack.copyWithCount(1));
                }
                if (getter.apply(horse) == null) {
                    return;
                }
                float was = (float) CURRENT_OPACITY.invoke();
                PUSH_OPACITY.invoke(was * alpha);
                try {
                    ((net.minecraft.client.renderer.entity.layers.RenderLayer) layer).render(pose, buffers, light, horse, limbSwing,
                            limbSwingAmount, partialTick, ageInTicks, headYaw, headPitch);
                } finally {
                    PUSH_OPACITY.invoke(was);
                }
            } finally {
                flags.handson_vanilla$setFlag(SADDLED, wasSaddled);
                if (wasUpgraded != null) {
                    UPGRADED_FLAG.set(horse, wasUpgraded);
                }
                body.handson_vanilla$setBodyArmor(wasWorn);
            }
        } catch (Throwable e) {
            previewFailed = true;
            HandsOnVanilla.LOGGER.warn("The mount station's see-through saddle and armour on Icy's Better Horses' horses are off", e);
        } finally {
            previewing = false;
        }
    }

    /** Whether {@code kind} is one of the game's own kinds, whose model the station's previews know. */
    static boolean isVanilla(EntityType<?> kind) {
        return "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(kind).getNamespace());
    }

    /** The menu slots of its storage grid in {@code menu}, empty for a menu it did not change. */
    public static Set<Integer> storageSlots(AbstractContainerMenu menu) {
        if (!changed(menu)) {
            return Set.of();
        }
        try {
            int start = (int) CHEST_START.invoke(menu);
            if (start < 0 || start >= menu.slots.size()) {
                return Set.of();
            }
            Container grid = menu.slots.get(start).container;
            java.util.HashSet<Integer> found = new java.util.HashSet<>();
            for (int i = start; i < menu.slots.size() && menu.slots.get(i).container == grid; i++) {
                found.add(i);
            }
            return found;
        } catch (Throwable e) {
            return Set.of();
        }
    }

    /** Whether its storage grid is in use (its upgraded saddle and a chest in its gear): the chest on the flank opens it. */
    public static boolean hasStorage(AbstractContainerMenu menu) {
        return changed(menu) && call(HAS_STORAGE, menu);
    }

    /**
     * What its screen writes about the horse, as tooltip lines: the horse's name, speed, jump and bond in its own words and
     * colours; empty where its screen writes nothing (no upgraded saddle on).
     */
    public static List<Component> info(AbstractContainerMenu menu, AbstractHorse horse) {
        List<Component> lines = new ArrayList<>();
        if (!changed(menu) || !call(UPGRADED, menu)) {
            return lines;
        }
        lines.add(horse.getDisplayName());
        double speed = horse.getAttributeValue(Attributes.MOVEMENT_SPEED) * 43.2;
        lines.add(Component.translatable("screen.icys-better-horses.inventory.speed", String.format(Locale.ROOT, "%.1f", speed))
                .withStyle(ChatFormatting.GRAY));
        try {
            double jump = (double) JUMP_BLOCKS.invoke(horse.getAttributeValue(Attributes.JUMP_STRENGTH));
            lines.add(Component.translatable("screen.icys-better-horses.inventory.jump", String.format(Locale.ROOT, "%.1f", jump))
                    .withStyle(ChatFormatting.GRAY));
            int bond = (int) BOND.invoke(DATA_OF.invoke(horse));
            int colour = bond >= 100 ? BOND_GOLD : bond >= 40 ? BOND_SILVER : BOND_BRONZE;
            MutableComponent line = Component.translatable("screen.icys-better-horses.manage.bond", bond);
            lines.add(line.withStyle(style -> style.withColor(colour)));
        } catch (Throwable e) {
            // Its jump or bond could not be read: speed alone, as the game knows it.
        }
        return lines;
    }

    private static boolean changed(AbstractContainerMenu menu) {
        return LAYOUT != null && LAYOUT.isInstance(menu);
    }

    private static boolean call(MethodHandle handle, AbstractContainerMenu menu) {
        try {
            return (boolean) handle.invoke(menu);
        } catch (Throwable e) {
            return false;
        }
    }
}
