package com.pockyl.handson_vanilla.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.Slot;

import com.pockyl.diegesis.api.station.MenuBinding;

import com.pockyl.handson_vanilla.client.MountCompat;

import java.util.List;

/**
 * The mount station's check of the animal's inventory as the game opens it: the game's own layouts (a horse, a donkey with a
 * chest, a llama with three columns, a camel) are taken, and so are up to three places other mods add (a lead's after the
 * armour, as Horseman's; a banner's of another container at the end, as More Banner Features'), found where they are; more
 * places, a plain slot past the animal's chest, or another menu make the station give way to the game's screen.
 */
public final class MountTests {
    private MountTests() {
    }

    public static void mountMenuLayouts(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        AbstractHorse horse = animal(helper, EntityType.HORSE, new CompoundTag());
        helper.assertTrue(MountCompat.menuChange(player, horse, menu(player, horse, 2)) == null, "a horse's menu is the game's");
        CompoundTag chested = new CompoundTag();
        chested.putBoolean("ChestedHorse", true);
        AbstractHorse donkey = animal(helper, EntityType.DONKEY, chested);
        helper.assertTrue(MountCompat.menuChange(player, donkey, menu(player, donkey, 17)) == null, "a donkey's chest is the game's");
        CompoundTag strong = chested.copy();
        strong.putInt("Strength", 3);
        AbstractHorse llama = animal(helper, EntityType.LLAMA, strong);
        helper.assertTrue(MountCompat.menuChange(player, llama, menu(player, llama, 11)) == null, "a llama's three columns are the game's");
        AbstractHorse camel = animal(helper, EntityType.CAMEL, new CompoundTag());
        helper.assertTrue(MountCompat.menuChange(player, camel, menu(player, camel, 2)) == null, "a camel's menu is the game's");
        // Another mod's place after the armour (as Horseman's lead) over an inventory one larger, before a donkey's chest.
        HorseInventoryMenu lead = menu(player, donkey, 18);
        lead.slots.add(2, place(lead.getSlot(0).container, 17));
        helper.assertTrue(MountCompat.menuChange(player, donkey, lead) == null, "a lead's place before the chest is taken");
        helper.assertTrue(MenuBinding.addedMountSlots(lead).equals(List.of(2)), "the lead's place is found after the armour");
        // A banner's place of a container of its own at the end (as More Banner Features').
        HorseInventoryMenu banner = menu(player, horse, 2);
        banner.slots.add(place(new SimpleContainer(1), 0));
        helper.assertTrue(MountCompat.menuChange(player, horse, banner) == null, "a banner's place at the end is taken");
        helper.assertTrue(MenuBinding.addedMountSlots(banner).equals(List.of(38)), "the banner's place is found at the end");
        HorseInventoryMenu crowded = menu(player, horse, 2);
        for (int i = 0; i < 4; i++) {
            crowded.slots.add(place(new SimpleContainer(1), 0));
        }
        helper.assertTrue(MountCompat.menuChange(player, horse, crowded) != null, "four added places give way");
        HorseInventoryMenu plain = menu(player, horse, 3);
        plain.slots.add(new Slot(plain.getSlot(0).container, 2, 8, 54));
        helper.assertTrue(MountCompat.menuChange(player, horse, plain) != null, "a plain slot past the chest gives way");
        helper.assertTrue(MountCompat.menuChange(player, horse, player.inventoryMenu) != null, "another menu gives way");
        helper.succeed();
    }

    private static AbstractHorse animal(GameTestHelper helper, EntityType<? extends AbstractHorse> type, CompoundTag tag) {
        AbstractHorse animal = type.create(helper.getLevel());
        animal.load(tag);
        return animal;
    }

    /** A place another mod adds: a slot of its own kind. */
    private static Slot place(Container container, int index) {
        return new Slot(container, index, 8, 54) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        };
    }

    private static HorseInventoryMenu menu(Player player, AbstractHorse animal, int size) {
        return new HorseInventoryMenu(7, player.getInventory(), new SimpleContainer(size), animal);
    }
}
