package com.pockyl.handson_vanilla.client;

import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.Slot;

import com.pockyl.diegesis.api.station.MenuBinding;

import com.pockyl.handson_vanilla.HandsOnVanilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether the mount station may take an animal's inventory as the game opened it, or gives way to the game's own screen,
 * where other mods' additions live: what a mod adds to the menu or the screen must keep working. Places other mods add to the
 * menu (Horseman's lead, More Banner Features' banner, Horseshoes, Icy's Better Horses' gear and banner) are the station's
 * too, up to {@link #MAX_EXTRAS}: what they hold hangs on the animal and goes on by a click, as the saddle does. Icy's storage
 * grid is not a place: it opens with the chest, on the game's screen ({@link IcyHorses}). Judged by the kind of change, not by the mod: a
 * menu that is not vanilla's, the game's own places moved, more added places than the station has, or a mod drawing on the
 * game's horse screen more than the frames of its places. What was found is logged once, so a player's {@code latest.log}
 * names it.
 */
public final class MountCompat {
    /** How many places other mods add to the animal's inventory the station shows; with more, the game's screen opens. */
    public static final int MAX_EXTRAS = 8;
    /**
     * Mixins into the game's horse screen that only move or restyle what the game draws there, or draw the frames of the places
     * their mod adds to the menu, which the station shows its own way: the station keeps the animal with them.
     */
    private static final Set<String> RESTYLES = Set.of(
            // Horse in a Boat: draws the horse in the screen lower while it sits in a boat.
            "me.legosteenjaap.horseinboat.mixin.HorseInventoryScreenMixin",
            // The frames of the places these mods add to the menu, which the station shows on the animal instead.
            // Horseman: its lead slot's frame, and the lead drawn from the horse in the screen while it is in that slot.
            "io.github.mortuusars.horseman.mixin.hitching.HorseInventoryScreenMixin",
            // More Banner Features: its banner slot's frame.
            "dev.svrt.domiirl.mbf.mixin.horse.AbstractMountInventoryScreenMixin",
            // Horseshoes (Fabric): its horseshoe slot's frame.
            "net.hyper_pigeon.horseshoes.mixin.HorseScreenMixin");
    /**
     * Mixins into the game's horse screen of mods whose additions the station shows its own way. Icy's Better Horses: the
     * frames of its gear, banner and storage places (worked on the animal, the storage with the chest), its speed, jump and
     * bond (the head's tooltip), and the player's own effects beside the screen (the game's HUD shows them at the station).
     */
    private static final Set<String> SHOWN = Set.of("icy.betterhorses.net.mixin.HorseInventoryScreenMixin");
    /**
     * Mods that add to the game's horse screen through the loader's screen events, without a mixin into it: a class of theirs
     * that is there means their additions are, and their screen opens instead of the station.
     */
    private static final java.util.Map<String, String> EVENT_ADDITIONS = java.util.Map.of(
            // Horse Statistics (Forge): health, speed, jump and owner drawn on the screen (ContainerScreenEvent.Render.Foreground).
            "Horse Statistics", "dev.nero.horsestatsmod.HorseStatsMod");

    private static final Set<String> LOGGED = new HashSet<>();
    /** What other mods add to the horse screen, found once: empty when nothing, else their names for the log. */
    private static List<String> screenAdditions;

    private MountCompat() {
    }

    /**
     * Whether the mount station takes {@code entity}'s inventory, which the game has just made {@code player}'s open menu; false
     * when another mod changes that menu or the screen the game would show (logged once per finding).
     */
    public static boolean takes(Player player, Entity entity) {
        if (!(entity instanceof AbstractHorse animal) || player == null) {
            return false;
        }
        String found = menuChange(player, animal, player.containerMenu);
        if (found == null) {
            List<String> screen = screenAdditions();
            found = screen.isEmpty() ? null : "other mods add to the game's horse screen: " + String.join(", ", screen);
        }
        if (found != null) {
            if (LOGGED.add(found)) {
                HandsOnVanilla.LOGGER.info("The mount station gives way to the game's screen of the animal's inventory ({}): {}",
                        entity.getType().toShortString(), found);
            }
            return false;
        }
        return true;
    }

    /**
     * What the station cannot show in {@code menu} as opened for {@code animal}, or null: vanilla's menu with its saddle and
     * armour places first, the chest the animal carries, the player's whole inventory, and at most {@link #MAX_EXTRAS} places
     * other mods add ({@link MenuBinding#addedMountSlots}).
     */
    public static String menuChange(Player player, AbstractHorse animal, AbstractContainerMenu menu) {
        if (menu == null || menu.getClass() != HorseInventoryMenu.class) {
            return "the open menu is " + (menu == null ? "none" : menu.getClass().getName()) + ", not the game's horse inventory";
        }
        List<Slot> slots = menu.slots;
        if (slots.size() < 2) {
            return "the menu has " + slots.size() + " slots";
        }
        Container inventory = slots.get(0).container;
        if (slots.get(0).getContainerSlot() != 0) {
            return "slot 0 is " + describe(slots.get(0)) + ", not the game's saddle";
        }
        // The armour is the animal's body slot, a container of its own.
        Slot armour = slots.get(1);
        if (armour.container != animal.getBodyArmorAccess() || armour.getContainerSlot() != 0) {
            return "slot 1 is " + describe(armour) + ", not the game's armour";
        }
        int chest = animal instanceof AbstractChestedHorse chested && chested.hasChest() ? 3 * chested.getInventoryColumns() : 0;
        int chestSlots = 0;
        Set<Integer> players = new HashSet<>();
        for (int i = 2; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.container == player.getInventory()) {
                players.add(slot.getContainerSlot());
            } else if (slot.getClass() == Slot.class && slot.container == inventory) {
                chestSlots++;
            }
        }
        if (chestSlots != chest) {
            return "the menu has " + chestSlots + " chest slots where the animal carries " + chest;
        }
        for (int i = 0; i < 36; i++) {
            if (!players.contains(i)) {
                return "the player's inventory slot " + i + " is not in the menu";
            }
        }
        List<Integer> added = places(menu);
        List<String> kinds = new ArrayList<>();
        for (int i : added) {
            kinds.add("[" + i + "] " + describe(slots.get(i)));
        }
        if (added.size() > MAX_EXTRAS) {
            return "other mods add " + added.size() + " places to the menu, the station shows " + MAX_EXTRAS + ": "
                    + String.join(", ", kinds);
        }
        if (!added.isEmpty() && LOGGED.add("added " + kinds)) {
            HandsOnVanilla.LOGGER.info("The mount station shows the places other mods add to the animal's inventory: {}",
                    String.join(", ", kinds));
        }
        return null;
    }

    /**
     * The places other mods add to {@code menu} that the station shows, in menu order ({@link MenuBinding#addedMountSlots}),
     * without Icy's storage grid, which the game's screen shows with the chest.
     */
    public static List<Integer> places(AbstractContainerMenu menu) {
        List<Integer> added = MenuBinding.addedMountSlots(menu);
        Set<Integer> storage = IcyHorses.storageSlots(menu);
        if (!storage.isEmpty()) {
            added.removeIf(storage::contains);
        }
        return added;
    }

    private static String describe(Slot slot) {
        return slot.getClass().getName() + " of " + slot.container.getClass().getName() + " [" + slot.getContainerSlot() + "]";
    }

    /** Other mods that draw on or add to the game's horse screen, found once. */
    private static List<String> screenAdditions() {
        if (screenAdditions == null) {
            List<String> found = new ArrayList<>(mixinsInto(HorseInventoryScreen.class));
            EVENT_ADDITIONS.forEach((mod, className) -> {
                if (present(className)) {
                    found.add(mod);
                }
            });
            screenAdditions = List.copyOf(found);
        }
        return screenAdditions;
    }

    /** The other mods' mixins applied to {@code target}, but those known to only restyle it: config and mixin class names. */
    private static List<String> mixinsInto(Class<?> target) {
        List<String> found = new ArrayList<>();
        try {
            org.spongepowered.asm.mixin.transformer.ClassInfo info = org.spongepowered.asm.mixin.transformer.ClassInfo.forName(
                    target.getName().replace('.', '/'));
            if (info == null) {
                return found;
            }
            for (org.spongepowered.asm.mixin.extensibility.IMixinInfo mixin : info.getAppliedMixins()) {
                String name = mixin.getClassName();
                if (!name.startsWith("com.pockyl.") && !RESTYLES.contains(name) && !SHOWN.contains(name)) {
                    found.add(mixin.getConfig().getName() + " " + name);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // Mixin's bookkeeping changed: the screen is judged by the known event mods only.
            if (LOGGED.add("mixin info")) {
                HandsOnVanilla.LOGGER.warn("Cannot list the mixins into {}: other mods' horse screen changes are not seen", target.getName(), e);
            }
        }
        return found;
    }

    private static boolean present(String className) {
        try {
            Class.forName(className, false, MountCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
