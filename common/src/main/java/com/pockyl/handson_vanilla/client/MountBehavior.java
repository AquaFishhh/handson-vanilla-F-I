package com.pockyl.handson_vanilla.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import net.minecraft.world.entity.animal.horse.ZombieHorse;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.MenuAccess;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.station.MenuBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * A ridden animal's saddle, armour and chest, put on by hand at the animal itself. The scene's places are written for a horse
 * seen from its left; they are moved here onto the body of the animal worked at (its kind's size and shape), those it does not
 * use are hidden (a llama has no saddle, a donkey no armour, a horse no chest), and the camera and places go to the animal's
 * right when the player stands there, or looks there from the saddle. The saddle and the armour are the animal's own: the slots
 * draw nothing, and as the game puts them on the model, the saddle drops onto the back and the animal shakes under the armour.
 * A click on the chest opens the game's own screen of the animal's inventory over the same menu: up to fifteen slots read best
 * as a grid on a screen. Places other mods add to the inventory (a lead, a banner, horseshoes) are worked the same way: what
 * they hold hangs on the flank as the thing itself and a click takes it off; what fits them goes on by a click on the body.
 * Icy's Better Horses: its breeds are sized by their height, its gear and banner hang as other mods' places do, its storage
 * opens with the chest on its own screen, and what its screen writes about the horse is the head's tooltip ({@link IcyHorses}).
 * Nothing goes on by itself; every click is vanilla's.
 */
final class MountBehavior implements StationBehavior {
    static final String SADDLE = "saddle";
    static final String ARMOR = "armor";
    static final String CHEST = "chest";
    /** The places other mods add to the animal's inventory ({@link MenuBinding#addedMountSlots}), {@code extra_0} on. */
    static final String EXTRA = "extra";
    /** The head: its tooltip is what another mod's screen writes about the animal (Icy's Better Horses' speed, jump, bond). */
    static final String INFO = "info";
    /** Places hung side by side in a row on the flank; more go in a second row above. */
    private static final int HOOKS_PER_ROW = 4;
    /** Seconds a hung thing takes to move along when another is put on or taken off before it. */
    private static final float HOOK_SHIFT = 0.15F;
    /** Frames between two readings of the head's tooltip. */
    private static final int INFO_EVERY = 10;
    /** The height of the game's horse, which the scene file's horse stands for. */
    private static final float HORSE_HEIGHT = 1.6F;
    /** The horse the scene file is written for: the camera follows the back of another kind by this share of the difference. */
    private static final Shape HORSE = Shape.horse(1.1F);
    /** How much farther the camera stands per unit of the animal's size than a horse's, in pixels. */
    private static final float CAMERA_FOLLOW = 84.0F;
    /** Pixels the camera stands farther back, and looks higher, when the player opens the station from the saddle. */
    private static final float RIDER_BACK = 26.0F;
    private static final float RIDER_RISE = 9.0F;
    /** The scene shot's direction, from its position to its target. */
    private static final float[] SHOT_DIR = {70.0F / 83.8F, -33.0F / 83.8F, 32.0F / 83.8F};
    /** The saddle is thrown from the camera's side: the model's +x is that side when the camera is on the animal's right. */
    private static final boolean SADDLE_FROM_PLUS_ON_RIGHT = false;

    /** Where things are on one kind's body, scene pixels for its left side; x is the distance out from the middle line. */
    private record Shape(float backTop, float saddleZ, float flankOut, float flankY, float flankZ, float chestOut, float chestY,
            float chestZ) {
        /** Vanilla's horse model at a render scale: body 10 wide, its top 21 pixels up, the saddle on its middle. */
        static Shape horse(float scale) {
            return new Shape(21.0F * scale, 0.5F * scale, 5.05F * scale, 16.0F * scale, -1.0F * scale, 8.0F * scale, 17.0F * scale,
                    5.0F * scale);
        }
    }

    private static final Shape LLAMA = new Shape(22.0F, 1.0F, 6.0F, 17.0F, 1.0F, 8.5F, 17.0F, 2.0F);
    /** The camel's saddle sits between its hump and neck, high up. */
    private static final Shape CAMEL = new Shape(37.0F, -0.5F, 7.5F, 26.0F, -0.5F, 7.5F, 26.0F, -0.5F);

    private Shape shape = HORSE;
    /** Whether the camera and the places are on the animal's right (mirrored across its middle line). */
    private boolean right;
    /** The animal's look as the model draws it last frame: saddled, armour or carpet on. */
    private boolean wasSaddled;
    private boolean wasDressed;
    /** Which of the added places held something last frame. */
    private final boolean[] wasHung = new boolean[MountCompat.MAX_EXTRAS];
    private boolean known;
    /** The animal's size against the scene file's horse. */
    private float size = 1.0F;
    /** Which places hang where now, in order along the flank; null until laid out. */
    private List<Integer> hooks;
    private List<Component> info = List.of();
    private int infoIn;

    @Override
    public void onSceneReady(StationView view) {
        view.setInventoryFilter(stack -> usable(view, stack));
    }

    @Override
    public void onOpen(StationView view) {
        AbstractHorse animal = animal(view);
        if (animal == null) {
            return;
        }
        shape = shapeOf(animal);
        right = onRight(view, animal);
        IcyHorses.working(animal);
        view.mirrorCamera(right ? 8.0F : Float.NaN);
        // The scene's shot frames a horse; another kind is looked at in its middle and from as far as its size asks.
        size = shape.flankY() / HORSE.flankY();
        // In the saddle the rider is in the picture too: a little farther back and higher.
        boolean ridden = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == animal;
        float farther = (size - 1.0F) * CAMERA_FOLLOW + (ridden ? RIDER_BACK : 0.0F);
        float sideways = -SHOT_DIR[0] * farther;
        view.moveCamera(right ? -sideways : sideways,
                shape.flankY() - HORSE.flankY() - SHOT_DIR[1] * farther + (ridden ? RIDER_RISE : 0.0F), -SHOT_DIR[2] * farther);
        boolean llama = animal instanceof Llama;
        float[] back = {0.0F, shape.backTop() + 0.9F, shape.saddleZ()};
        float[] body = {0.0F, shape.flankY(), shape.flankZ()};
        place(view, SADDLE, back, size, animal.isSaddleable());
        // A llama's carpet lies on its back where a horse's saddle would; a horse's armour covers its body.
        place(view, ARMOR, llama ? back : body, size, animal.canUseSlot(EquipmentSlot.BODY));
        place(view, SADDLE + "_zone", body, size, animal.isSaddleable());
        place(view, ARMOR + "_zone", body, size, animal.canUseSlot(EquipmentSlot.BODY));
        // The chest hanging on the flank: a click opens the inventory's own screen (shown in frame while there is one).
        place(view, CHEST, new float[] {shape.chestOut(), shape.chestY(), shape.chestZ()}, size, hasChest(view, animal));
        // What other mods' places hold hangs on the flank, laid out in frame as it changes.
        for (int i = 0; i < MountCompat.MAX_EXTRAS; i++) {
            place(view, EXTRA + "_" + i, hook(i), size, false);
            view.node(EXTRA + "_" + i).ifPresent(node -> node.rotateTo(0.0F, right ? 180.0F : 0.0F, 0.0F, 0.0F));
        }
        place(view, EXTRA + "_zone", body, size, true);
        // The head, for what another mod's screen writes about the animal; enabled in frame while there is something to read.
        place(view, INFO, new float[] {0.0F, shape.backTop() + 1.0F * size, -16.0F * size}, size, true);
        hooks = null;
        info = List.of();
        infoIn = 0;
        known = false;
    }

    /**
     * Where the {@code k}th hung thing hangs: low on the flank, from the middle forward and clear of a chest, facing the camera;
     * past {@link #HOOKS_PER_ROW} a second row above.
     */
    private float[] hook(int k) {
        float first = Math.min(shape.flankZ() - 2.5F * size, shape.chestZ() - 4.0F * size - 1.5F);
        int row = k / HOOKS_PER_ROW;
        return new float[] {shape.flankOut() + 0.3F, shape.flankY() - 3.5F + 5.0F * size * row,
                first - 3.5F * size * (k % HOOKS_PER_ROW)};
    }

    /** Whether the animal carries a chest the station opens: the game's (a donkey's, a mule's, a llama's) or Icy's storage. */
    private static boolean hasChest(StationView view, AbstractHorse animal) {
        if (animal instanceof AbstractChestedHorse chested && chested.hasChest()) {
            return true;
        }
        AbstractContainerMenu handle = view.menu() == null ? null : view.menu().handle();
        return handle != null && IcyHorses.hasStorage(handle);
    }

    /**
     * Moves a place from where the scene file has it to {@code at} on this animal ({@code x} out from the middle line on the
     * camera's side, {@code y} up, {@code z} along), sized to its body, and keeps it only where the animal uses it.
     */
    private void place(StationView view, String id, float[] at, float size, boolean used) {
        view.node(id).ifPresent(node -> {
            Vector3fc rest = node.definition().transform().pos();
            float x = right ? 8.0F + at[0] : 8.0F - at[0];
            node.moveTo(x - rest.x(), at[1] - rest.y(), 8.0F + at[2] - rest.z(), 0.0F);
            node.scaleTo(size, 0.0F);
            node.setVisible(used);
            node.setEnabled(used);
        });
    }

    @Override
    public void frame(StationView view, float dt) {
        AbstractHorse animal = animal(view);
        if (animal == null) {
            return;
        }
        preview(view, animal);
        boolean saddled = animal.isSaddled();
        boolean dressed = animal instanceof Llama llama ? llama.getSwag() != null : animal.isWearingBodyArmor();
        if (known && view.isFocused()) {
            if (saddled && !wasSaddled) {
                // The game put the saddle on the model just now (its sound is the server's): it drops onto the back from where
                // the hand let it go.
                view.playEntityGesture(gesture(animal, right == SADDLE_FROM_PLUS_ON_RIGHT ? "saddle_on_plus" : "saddle_on_minus"));
            } else if (!saddled && wasSaddled) {
                view.playEntityGesture(gesture(animal, "unburdened"));
                StationHands.play(view, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SADDLE, 0.6F, 0.9F);
            }
            if (dressed && !wasDressed) {
                view.playEntityGesture(gesture(animal, "armor_on"));
            } else if (!dressed && wasDressed) {
                view.playEntityGesture(gesture(animal, "unburdened"));
                StationHands.play(view, animal instanceof Llama ? SoundEvents.WOOL_BREAK : SoundEvents.ARMOR_EQUIP_IRON.value(), ARMOR, 0.6F,
                        0.9F);
            }
        }
        List<Integer> added = added(view);
        AbstractContainerMenu handle = view.menu() == null ? null : view.menu().handle();
        layOut(view, handle, added);
        boolean chest = hasChest(view, animal);
        view.node(CHEST).ifPresent(node -> {
            node.setVisible(chest);
            node.setEnabled(chest);
        });
        if (--infoIn <= 0) {
            infoIn = INFO_EVERY;
            List<Component> read = handle == null ? List.of() : IcyHorses.info(handle, animal);
            if (!read.equals(info)) {
                info = read;
                MutableComponent text = Component.empty();
                for (int i = 0; i < read.size(); i++) {
                    text.append(i == 0 ? Component.empty() : Component.literal("\n")).append(read.get(i));
                }
                view.node(INFO).ifPresent(node -> node.setTooltip(read.isEmpty() ? null : text));
            }
        }
        boolean reads = !info.isEmpty() && (handle == null || handle.getCarried().isEmpty());
        view.node(INFO).ifPresent(node -> node.setEnabled(reads));
        for (int i = 0; i < MountCompat.MAX_EXTRAS; i++) {
            boolean hung = handle != null && i < added.size() && handle.getSlot(added.get(i)).hasItem();
            if (known && view.isFocused() && hung != wasHung[i]) {
                // Tied on or untied: a soft strap's sound where it hangs (the other mod's own sound, if any, is the server's).
                StationHands.play(view, SoundEvents.ARMOR_EQUIP_LEATHER.value(), EXTRA + "_" + i, 0.45F, hung ? 1.15F : 0.95F);
            }
            wasHung[i] = hung;
        }
        wasSaddled = saddled;
        wasDressed = dressed;
        known = true;
    }

    /**
     * Hangs what the places hold side by side, in their order and without gaps: one put on or taken off moves the others along.
     */
    private void layOut(StationView view, AbstractContainerMenu handle, List<Integer> added) {
        List<Integer> hung = new ArrayList<>();
        for (int i = 0; i < added.size(); i++) {
            if (handle != null && handle.getSlot(added.get(i)).isActive() && handle.getSlot(added.get(i)).hasItem()) {
                hung.add(i);
            }
        }
        if (hung.equals(hooks)) {
            return;
        }
        float seconds = hooks == null ? 0.0F : HOOK_SHIFT;
        hooks = hung;
        for (int k = 0; k < hung.size(); k++) {
            float[] at = hook(k);
            view.node(EXTRA + "_" + hung.get(k)).ifPresent(node -> {
                Vector3fc rest = node.definition().transform().pos();
                float x = right ? 8.0F + at[0] : 8.0F - at[0];
                node.moveTo(x - rest.x(), at[1] - rest.y(), 8.0F + at[2] - rest.z(), seconds);
            });
        }
    }

    @Override
    public void onEvent(StationView view, SceneEvent event) {
        if (event instanceof SceneEvent.Click click && CHEST.equals(click.node()) && view.menu() != null) {
            AbstractHorse animal = animal(view);
            LocalPlayer player = Minecraft.getInstance().player;
            if (animal != null && player != null) {
                StationHands.play(view, SoundEvents.ARMOR_EQUIP_LEATHER.value(), CHEST, 0.5F, 1.2F);
                view.menu().showScreen(menu -> menu instanceof HorseInventoryMenu horseMenu
                        ? new HorseInventoryScreen(horseMenu, player.getInventory(), animal, animal.getInventoryColumns()) : null);
            }
        }
    }

    @Override
    public void onClose(StationView view) {
        MountPreview.clear();
        IcyHorses.working(null);
    }

    /**
     * What the hand carries over the animal: a saddle, armour or carpet it would take is shown on it see-through; the places for
     * taking off are out of the cursor's way meanwhile, unless the carried thing swaps with what is there (as vanilla's click does).
     */
    private void preview(StationView view, AbstractHorse animal) {
        MenuAccess menu = view.menu();
        AbstractContainerMenu handle = menu == null ? null : menu.handle();
        ItemStack carried = handle == null ? ItemStack.EMPTY : handle.getCarried();
        if (handle != null && carried.isEmpty() && view.trackedHand().isPresent()) {
            // Tracked hands (VR) have no cursor: what a fist took out of the inventory is carried to the animal, the one that
            // fits first.
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack fist = view.inFist(hand);
                if (!fist.isEmpty() && (carried.isEmpty() || !fits(handle, carried) && fits(handle, fist))) {
                    carried = fist;
                }
            }
        }
        ItemStack shown = ItemStack.EMPTY;
        if (handle != null && MountPreview.previewed(carried)) {
            for (int slot = 0; slot < 2; slot++) {
                if (handle.getSlot(slot).isActive() && !handle.getSlot(slot).hasItem() && handle.getSlot(slot).mayPlace(carried)) {
                    shown = carried;
                }
            }
        }
        MountPreview.show(view.isFocused() ? animal : null, shown);
        for (int slot = 0; slot < 2; slot++) {
            boolean active = handle != null && handle.getSlot(slot).isActive();
            boolean swaps = active && handle.getSlot(slot).hasItem() && handle.getSlot(slot).mayPlace(carried);
            boolean takes = active && (carried.isEmpty() || swaps);
            view.node(slot == 0 ? SADDLE : ARMOR).ifPresent(node -> node.setEnabled(takes));
            // Both zones cover the whole body: only the one whose slot takes what the hand carries is there for the click, or
            // the saddle's would catch armour carried to an unsaddled horse and refuse it.
            boolean fits = active && !carried.isEmpty() && handle.getSlot(slot).mayPlace(carried);
            view.node((slot == 0 ? SADDLE : ARMOR) + "_zone").ifPresent(node -> node.setEnabled(fits));
        }
        // Other mods' places: what they hold hangs on the flank and is taken off by a click; what fits them goes on by a click on
        // the body, unless the saddle's or the armour's zone takes it.
        List<Integer> added = handle == null ? List.of() : added(view);
        boolean worn = handle != null && !carried.isEmpty() && (fitsSlot(handle, 0, carried) || fitsSlot(handle, 1, carried));
        boolean tiesOn = false;
        for (int i = 0; i < MountCompat.MAX_EXTRAS; i++) {
            net.minecraft.world.inventory.Slot slot = i < added.size() ? handle.getSlot(added.get(i)) : null;
            boolean active = slot != null && slot.isActive();
            boolean hung = active && slot.hasItem();
            boolean takes = hung && (carried.isEmpty() || slot.mayPlace(carried));
            view.node(EXTRA + "_" + i).ifPresent(node -> {
                node.setVisible(hung);
                node.setEnabled(takes);
            });
            tiesOn |= active && !carried.isEmpty() && !slot.hasItem() && slot.mayPlace(carried);
        }
        boolean zone = tiesOn && !worn;
        view.node(EXTRA + "_zone").ifPresent(node -> node.setEnabled(zone));
    }

    /** Whether the menu's slot {@code slot} is in use and takes {@code stack}. */
    private static boolean fitsSlot(AbstractContainerMenu handle, int slot, ItemStack stack) {
        return handle.getSlot(slot).isActive() && handle.getSlot(slot).mayPlace(stack);
    }

    /** The menu slots of the places other mods add to the animal's inventory, at most as many as the station shows. */
    private static List<Integer> added(StationView view) {
        MenuAccess menu = view.menu();
        AbstractContainerMenu handle = menu == null ? null : menu.handle();
        if (handle == null) {
            return List.of();
        }
        List<Integer> added = MountCompat.places(handle);
        return added.size() > MountCompat.MAX_EXTRAS ? added.subList(0, MountCompat.MAX_EXTRAS) : added;
    }

    /** Whether the saddle's, the armour's or another mod's place on the animal takes {@code stack}. */
    private static boolean fits(AbstractContainerMenu handle, ItemStack stack) {
        for (int slot = 0; slot < 2; slot++) {
            if (fitsSlot(handle, slot, stack)) {
                return true;
            }
        }
        List<Integer> added = MountCompat.places(handle);
        for (int i = 0; i < Math.min(added.size(), MountCompat.MAX_EXTRAS); i++) {
            if (fitsSlot(handle, added.get(i), stack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * What the animal wears, by the menu's own slots: a saddle, its armour or carpet, and what other mods' places take (a lead,
     * a banner, horseshoes); the chest has its own screen.
     */
    private static boolean usable(StationView view, ItemStack stack) {
        MenuAccess menu = view.menu();
        AbstractContainerMenu handle = menu == null ? null : menu.handle();
        return !stack.isEmpty() && handle != null && fits(handle, stack);
    }

    /**
     * The scene's gesture {@code name} for this kind: a llama's and a camel's head is their part {@code head}; a horse's head is
     * {@code head_parts}, its {@code head} only the skull inside, which turned alone parts from the muzzle. Icy's Better Horses'
 * breeds have gestures of their own ({@code _icy}): its parts are named otherwise and its saddle is a layer's model.
     */
    private static String gesture(AbstractHorse animal, String name) {
        if (IcyHorses.isBreed(animal.getType())) {
            // Icy's Better Horses' model: its neck holds the head, its saddle is drawn by a layer and does not fly.
            return name + "_icy";
        }
        return animal instanceof Llama || animal instanceof Camel ? name + "_head" : name;
    }

    private static AbstractHorse animal(StationView view) {
        Entity entity = view.entity().orElse(null);
        return entity instanceof AbstractHorse horse ? horse : null;
    }

    private static Shape shapeOf(AbstractHorse animal) {
        if (!IcyHorses.isVanilla(animal.getType()) && !(animal instanceof Camel) && !(animal instanceof Llama)) {
            // Another mod's breed (Icy's Better Horses': a draught horse to a pony): a horse as tall as it is.
            return Shape.horse(Math.max(0.75F, Math.min(1.6F, HORSE.flankY() / 16.0F * animal.getBbHeight() / HORSE_HEIGHT)));
        }
        if (animal instanceof Camel) {
            return CAMEL;
        }
        if (animal instanceof Llama) {
            return LLAMA;
        }
        if (animal instanceof Donkey) {
            return Shape.horse(0.87F);
        }
        if (animal instanceof Mule) {
            return Shape.horse(0.92F);
        }
        if (animal instanceof SkeletonHorse || animal instanceof ZombieHorse) {
            return Shape.horse(1.0F);
        }
        return HORSE;
    }

    /**
     * Whether the player is on the animal's right (scene +x): where they stand, or, in its saddle, where they look. The scene's
     * x runs across the animal, its middle line at 8.
     */
    private static boolean onRight(StationView view, AbstractHorse animal) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        Vec3 middle = view.toWorld(8.0F, 0.0F, 8.0F);
        Vec3 across = view.toWorld(9.0F, 0.0F, 8.0F).subtract(middle);
        Vec3 toward = player.getVehicle() == animal ? player.getLookAngle() : player.position().subtract(middle);
        return across.x * toward.x + across.z * toward.z > 0.0;
    }
}
