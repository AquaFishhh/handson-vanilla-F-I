package com.pockyl.handson_vanilla.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.MenuAccess;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.client.TrackedHand;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.impl.client.hands.HandProps;

/**
 * The grindstone worked by hand, however it hangs (floor, wall, ceiling) and from whichever side the player comes. The block is
 * swapped for its legs and its wheel, turned as the block stands; the two stacks stand before the face of the wheel the camera
 * sees, as if held to it, and what they make hovers over the wheel. A click on the wheel or on what hovers grinds: the stacks are
 * pressed to the stone, the wheel turns once round, sparks fly off it (and the enchantments' glints, when there are any), and at
 * the touch the result is taken with the vanilla click on the result slot (plain: onto the cursor; shift: into the inventory).
 * The experience orbs and the grinding sound are the server's own. Clicks during a grind grind again after it. With nothing to
 * make the wheel only turns a quarter. All of it is local.
 */
final class GrindstoneBehavior implements StationBehavior {
    static final String INPUT = "input";
    private static final String BODY = "body";
    private static final String WHEEL = "wheel";
    private static final String RESULT = "result";
    private static final String[] INPUTS = {"input_0", "input_1"};
    /** The vanilla menu's slots: two inputs, the result. */
    private static final int RESULT_SLOT = 2;

    /** The wheel's middle in the block's own model (on the floor), and half its size along its axle, up and across. */
    private static final Vector3f WHEEL_MIDDLE = new Vector3f(8.0F, 10.0F, 8.0F);
    private static final Vector3f WHEEL_HALF = new Vector3f(4.0F, 6.0F, 6.0F);
    /** Where the scene file places things: for a floor grindstone whose rim faces the camera, the rim at z 2. */
    private static final float SCENE_FRONT = 2.0F;
    /** How far before the wheel's face the stacks stand, where they touch it while grinding, and their place across and down. */
    private static final float HELD_OFF = 1.4F;
    private static final float TOUCH_OFF = 0.35F;
    private static final float HELD_ACROSS = 2.6F;
    private static final float HELD_DOWN = 1.8F;
    /** Held to the rim beside the wheel: a little towards the camera from the wheel's middle. */
    private static final float SIDE_FORWARD = 3.0F;
    /** How high over the wheel's top the result hovers. */
    private static final float RESULT_OVER = 1.2F;

    /** Seconds: the stacks pressed to the stone, the turn of the wheel, the stacks let go. */
    private static final float PRESS = 0.12F;
    private static final float TURN = 0.5F;
    private static final float TAKE_AT = 0.12F;
    private static final float LET_GO = 0.15F;
    private static final float NUDGE = 0.4F;
    private static final float SPARKS_EVERY = 0.04F;
    private static final int MOST_QUEUED = 8;
    private static final int SPARK_COLOR = 0xFFFFC870;
    private static final int GLINT_COLOR = 0xFFC890FF;
    /** The result hovering over the wheel. */
    private static final float RESULT_SIZE = 4.4F;

    private enum Phase { IDLE, PRESSING, GRINDING, LETTING_GO }

    private Phase phase = Phase.IDLE;
    /** Whether the player's model holds a piece to the stone. */
    private boolean inHand;
    private float phaseTime;
    private float clock;
    private float sparksIn;
    private boolean grindAll;
    private boolean taken;
    private boolean glints;
    private int queued;
    /** How the block's model stands in the scene: the turn about x (wall, ceiling), then about y; the wheel's own turn on top. */
    private float pitch;
    private float yaw;
    private float spun;
    /** Where the wheel's middle is in the scene, the face the camera sees (scene z), and the wheel's top. */
    private final Matrix3f toWheel = new Matrix3f();
    private final Vector3f middle = new Vector3f(WHEEL_MIDDLE);
    private float front = SCENE_FRONT;
    private float top = WHEEL_MIDDLE.y() + WHEEL_HALF.y();
    /**
     * Whether the wheel's axle runs along the camera's view (the player came to the grindstone's side): the axle and a leg stand
     * before the round face then, so the stacks are held to the rim left and right of the wheel instead, {@code side} from its middle.
     */
    private boolean faceOn;
    private float side;
    private final HoveringResult result = new HoveringResult(RESULT_SIZE, true);
    /**
     * Tracked hands (VR): the hand that holds the wheel's rim, or null; where round the axle it was last frame (radians), and
     * how far the wheel has been turned by it since the last grind.
     */
    private InteractionHand cranking;
    private float crankAngle = Float.NaN;
    private float crankFeltIn;
    private float grindingTime;
    private boolean pressedByHand;
    private ItemStack grindingResult = ItemStack.EMPTY;
    private InteractionHand toolHand;
    private ItemStack tool = ItemStack.EMPTY;
    private float toolTime;
    private float toolSoundIn;

    @Override
    public void onSceneReady(StationView view) {
        view.setInventoryFilter(GrindstoneBehavior::usable);
        view.node(RESULT).ifPresent(node -> node.setPainter((poseStack, buffers, light) -> {
            GrindstoneMenu menu = grindstone(view);
            ItemStack made = menu == null ? ItemStack.EMPTY : menu.getSlot(RESULT_SLOT).getItem();
            if (phase == Phase.GRINDING && !taken) {
                return;
            }
            result.paint(view.level(), made, clock, poseStack, buffers, light);
        }));
    }

    /** What the grindstone takes: what can be worn down or repaired, and anything enchanted (vanilla's slot rule). */
    static boolean usable(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // The open menu's own rule, so what other mods let in counts too (Supplementaries' enchanted golden apple).
        if (StationHover.menu() instanceof net.minecraft.world.inventory.GrindstoneMenu grindstone) {
            return grindstone.getSlot(0).mayPlace(stack) || grindstone.getSlot(1).mayPlace(stack);
        }
        return stack.isDamageableItem() || stack.is(Items.ENCHANTED_BOOK) || stack.isEnchanted();
    }

    @Override
    public void onOpen(StationView view) {
        stand(view);
        resetTool();
        phase = Phase.IDLE;
        queued = 0;
        held(view, HELD_OFF, 0.0F);
    }

    /**
     * Turns the legs and the wheel as the block stands, in the blockstate's way (its x turn, then its y turn) and then into the
     * scene, which faces the player; places the stacks, the result and the camera by where the wheel's middle and face are now.
     */
    private void stand(StationView view) {
        BlockState state = view.level().getBlockState(view.pos());
        AttachFace face = state.getOptionalValue(GrindstoneBlock.FACE).orElse(AttachFace.FLOOR);
        Direction facing = state.getOptionalValue(GrindstoneBlock.FACING).orElse(Direction.NORTH);
        int blockX = face == AttachFace.WALL ? 90 : face == AttachFace.CEILING ? 180 : 0;
        int blockY = (turn(facing) + (face == AttachFace.CEILING ? 180 : 0)) % 360;
        // The blockstate turns clockwise as seen from the axis' positive end, JOML the other way.
        pitch = -blockX;
        yaw = turn(view.facing()) - blockY;
        spun = 0.0F;
        Matrix3f rotation = new Matrix3f().rotationYXZ((float) Math.toRadians(yaw), (float) Math.toRadians(pitch), 0.0F);
        rotation.transpose(toWheel);
        rotation.transform(new Vector3f(WHEEL_MIDDLE).sub(8.0F, 8.0F, 8.0F), middle).add(8.0F, 8.0F, 8.0F);
        float depth = 0.0F;
        float height = 0.0F;
        side = 0.0F;
        for (int column = 0; column < 3; column++) {
            depth += Math.abs(rotation.get(column, 2)) * WHEEL_HALF.get(column);
            height += Math.abs(rotation.get(column, 1)) * WHEEL_HALF.get(column);
            side += Math.abs(rotation.get(column, 0)) * WHEEL_HALF.get(column);
        }
        faceOn = Math.abs(rotation.get(0, 2)) > 0.5F;
        front = middle.z - depth;
        top = middle.y + height;
        view.node(BODY).ifPresent(node -> node.rotateTo(pitch, yaw, 0.0F, 0.0F));
        view.node(WHEEL).ifPresent(node -> {
            node.moveTo(middle.x - WHEEL_MIDDLE.x(), middle.y - WHEEL_MIDDLE.y(), middle.z - WHEEL_MIDDLE.z(), 0.0F);
            node.rotateTo(pitch, yaw, 0.0F, 0.0F);
        });
        view.node(RESULT).ifPresent(node -> {
            org.joml.Vector3fc rest = node.definition().transform().pos();
            node.moveTo(middle.x - rest.x(), top + RESULT_OVER - rest.y(), middle.z - rest.z(), 0.0F);
        });
        view.moveCamera(middle.x - WHEEL_MIDDLE.x(), middle.y - WHEEL_MIDDLE.y(), front - SCENE_FRONT);
    }

    /** A direction as the blockstate's y turn: north 0, east 90, south 180, west 270. */
    private static int turn(Direction direction) {
        return ((int) direction.toYRot() + 180) % 360;
    }

    /** The stacks stand {@code off} from the stone: before the rim the camera sees, or at the rim left and right of the wheel. */
    private void held(StationView view, float off, float seconds) {
        for (int i = 0; i < INPUTS.length; i++) {
            Vector3f at = touch(i, off);
            view.node(INPUTS[i]).ifPresent(node -> {
                org.joml.Vector3fc rest = node.definition().transform().pos();
                node.moveTo(at.x - rest.x(), at.y - HELD_DOWN - rest.y(), at.z - rest.z(), seconds);
            });
        }
    }

    /** Where stack {@code i} (0 on the camera's left) is held {@code off} from the stone, at the height of the wheel's middle. */
    private Vector3f touch(int i, float off) {
        float sign = i == 0 ? 1.0F : -1.0F;
        return faceOn ? new Vector3f(middle.x + sign * (side + off), middle.y, middle.z - SIDE_FORWARD)
                : new Vector3f(middle.x + sign * HELD_ACROSS, middle.y, front - off);
    }

    @Override
    public void onClose(StationView view) {
        resetTool();
        cranking = null;
        phase = Phase.IDLE;
        queued = 0;
    }

    @Override
    public void frame(StationView view, float dt) {
        clock += dt;
        phaseTime += dt;
        boolean shown = view.isBlockHidden();
        view.node(BODY).ifPresent(node -> node.setVisible(shown));
        view.node(WHEEL).ifPresent(node -> node.setVisible(shown));
        GrindstoneMenu menu = grindstone(view);
        ItemStack made = menu == null ? ItemStack.EMPTY : menu.getSlot(RESULT_SLOT).getItem();
        view.node(RESULT).ifPresent(node -> result.frame(node, made, !(phase == Phase.GRINDING && !taken), dt));
        if (inHand && (phase == Phase.IDLE || phase == Phase.LETTING_GO)) {
            inHand = false;
            view.releaseNode();
        }
        switch (phase) {
            case PRESSING -> {
                if (phaseTime >= PRESS) {
                    spun += 360.0F;
                    view.node(WHEEL).ifPresent(node -> node.rotateTo(pitch + spun, yaw, 0.0F, TURN));
                    to(Phase.GRINDING);
                    taken = false;
                    sparksIn = 0.0F;
                }
            }
            case GRINDING -> {
                if (!taken && phaseTime >= TAKE_AT) {
                    taken = true;
                    take(view);
                }
                sparksIn -= dt;
                if (sparksIn <= 0.0F && phaseTime < TURN * 0.8F) {
                    sparksIn = SPARKS_EVERY;
                    sparks(view);
                }
                if (phaseTime >= TURN) {
                    if (queued > 0 && canTake(view, false)) {
                        queued--;
                        begin(view, false);
                    } else {
                        queued = 0;
                        held(view, HELD_OFF, LET_GO);
                        to(Phase.LETTING_GO);
                    }
                }
            }
            case LETTING_GO -> {
                if (phaseTime >= LET_GO) {
                    to(Phase.IDLE);
                }
            }
            default -> {
            }
        }
        if (!grindHeldTool(view, menu, dt)) {
            crank(view, dt);
        }
    }

    /** A tool kept against the stone drives the wheel. The input goes to the real menu only after the contact time. */
    private boolean grindHeldTool(StationView view, GrindstoneMenu menu, float dt) {
        if (phase != Phase.IDLE || menu == null || !menu.getCarried().isEmpty()
                || menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem()) {
            resetTool();
            return false;
        }
        for (InteractionHand side : InteractionHand.values()) {
            TrackedHand hand = view.trackedHand(side).orElse(null);
            if (hand == null || !hand.stack().isEnchanted() && !hand.stack().is(Items.ENCHANTED_BOOK)
                    || !menu.getSlot(0).mayPlace(hand.stack())) {
                continue;
            }
            Vector3f at = toolContact(hand);
            if (at == null) {
                continue;
            }
            if (toolHand != side || !ItemStack.matches(tool, hand.stack())) {
                resetTool();
                toolHand = side;
                tool = hand.stack().copy();
                cranking = null;
            }
            if (toolTime >= HAND_GRIND_SECONDS) {
                return true;
            }
            toolTime += dt;
            spun = Mth.wrapDegrees(spun + TOOL_SPIN * dt);
            view.node(WHEEL).ifPresent(node -> node.rotateTo(pitch + spun, yaw, 0.0F, 0.0F));
            sparksIn -= dt;
            if (sparksIn <= 0.0F) {
                sparksIn = SPARKS_EVERY;
                view.spawnParticles(DiegesisParticles.SPARK, at, new Vector3f(2.0F, 2.0F, -5.0F), 5.0F, 2, SPARK_COLOR);
                view.spawnParticles(DiegesisParticles.GLINT, at, new Vector3f(0.0F, 3.0F, -1.0F), 2.0F, 1, GLINT_COLOR);
                view.feelHand(side, HandFeel.GRIND, 0.45F);
            }
            toolSoundIn -= dt;
            if (toolSoundIn <= 0.0F) {
                toolSoundIn = 0.65F;
                play(view, SoundEvents.GRINDSTONE_USE, WHEEL, 0.30F, 1.15F);
            }
            if (toolTime >= HAND_GRIND_SECONDS) {
                finishHeldTool(view, menu, side);
            }
            return true;
        }
        resetTool();
        return false;
    }

    private Vector3f toolContact(TrackedHand hand) {
        Vector3f tip = new Vector3f(hand.position());
        // A held tool reaches past the palm, so either the axe head or the grip close to the rim can start grinding.
        for (int step = 0; step < 3; step++) {
            Vector3f local = toWheel.transform(new Vector3f(tip).sub(middle));
            float radius = Mth.sqrt(local.y * local.y + local.z * local.z);
            if (Math.abs(local.x) <= WHEEL_HALF.x() + TOOL_REACH && Math.abs(radius - WHEEL_HALF.y()) <= TOOL_REACH) {
                return tip;
            }
            tip.fma(2.75F, hand.direction());
        }
        return null;
    }

    private void finishHeldTool(StationView view, GrindstoneMenu menu, InteractionHand side) {
        LocalPlayer player = Minecraft.getInstance().player;
        MenuAccess clicks = view.menu();
        if (player == null || clicks == null) {
            return;
        }
        if (!HandProps.heldStack(side).isEmpty()) {
            if (view.layFromHand(side, INPUTS[0], 1) > 0) {
                clicks.click(RESULT_SLOT, 0, ClickType.QUICK_MOVE);
            }
            return;
        }
        int slot = side == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
        if (!ItemStack.matches(HandProps.equippedStack(player, side), tool)) {
            return;
        }
        clicks.click(0, slot, ClickType.SWAP);
        if (!menu.getSlot(RESULT_SLOT).hasItem()) {
            if (menu.getSlot(0).hasItem() && player.getInventory().getItem(slot).isEmpty()) {
                clicks.click(0, slot, ClickType.SWAP);
            }
            return;
        }
        if (player.getInventory().getItem(slot).isEmpty()) {
            clicks.click(RESULT_SLOT, slot, ClickType.SWAP);
        } else {
            clicks.click(RESULT_SLOT, 0, ClickType.QUICK_MOVE);
        }
    }

    private void resetTool() {
        toolHand = null;
        tool = ItemStack.EMPTY;
        toolTime = 0.0F;
        toolSoundIn = 0.0F;
    }

    /** Turn the rim by hand and press the inserted piece against it with the other palm. */
    private void crank(StationView view, float dt) {
        if (cranking == null) {
            return;
        }
        TrackedHand hand = view.trackedHand(cranking).orElse(null);
        float angle = hand == null || !hand.closed() || phase != Phase.IDLE ? Float.NaN : rimAngle(hand.position());
        if (Float.isNaN(angle)) {
            letGoOfWheel(view);
            return;
        }
        if (dt < 0.004F) {
            return;
        }
        float step = Float.isNaN(crankAngle) ? 0.0F : wrap(angle - crankAngle);
        crankAngle = angle;
        if (Math.abs(step) > Mth.HALF_PI) {
            return; // A lost tracking sample is not a turn of the stone.
        }
        spun = wrap((spun + step * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD) * Mth.RAD_TO_DEG;
        view.node(WHEEL).ifPresent(node -> node.rotateTo(pitch + spun, yaw, 0.0F, 0.0F));
        float speed = Math.abs(step) / dt;
        GrindstoneMenu menu = grindstone(view);
        ItemStack result = menu == null ? ItemStack.EMPTY : menu.getSlot(RESULT_SLOT).getItem();
        if (!ItemStack.matches(result, grindingResult)) {
            grindingResult = result.copy();
            grindingTime = 0.0F;
        }
        boolean pressing = canTake(view, false) && pressesPiece(view);
        if (pressing != pressedByHand) {
            pressedByHand = pressing;
            held(view, pressing ? TOUCH_OFF : HELD_OFF, pressing ? PRESS : LET_GO);
        }
        sparksIn -= dt;
        crankFeltIn -= dt;
        if (speed > CRANK_SLOWEST && crankFeltIn <= 0.0F) {
            crankFeltIn = CRANK_FEEL_EVERY;
            view.feelHand(cranking, HandFeel.GRIND, Mth.clamp(speed / CRANK_FULL, 0.2F, 1.0F) * (pressing ? 1.0F : 0.5F));
        }
        if (!pressing || speed <= CRANK_SLOWEST) {
            return;
        }
        grindingTime += dt;
        if (sparksIn <= 0.0F) {
            sparksIn = SPARKS_EVERY;
            sparks(view);
        }
        if (grindingTime >= HAND_GRIND_SECONDS) {
            grindingTime = 0.0F;
            grindAll = false;
            take(view);
            glints = enchanted(view);
        }
    }

    private boolean pressesPiece(StationView view) {
        InteractionHand side = cranking == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        TrackedHand hand = view.trackedHand(side).orElse(null);
        if (hand == null || !hand.stack().isEmpty()) {
            return false;
        }
        for (int i = 0; i < INPUTS.length; i++) {
            if (!view.state().getItem(SlotRef.of(INPUT, i)).isEmpty()
                    && touch(i, TOUCH_OFF).distanceSquared(hand.position()) <= PIECE_REACH * PIECE_REACH) {
                return true;
            }
        }
        return false;
    }

    /** Where round the axle the palm is (radians), or NaN when it is not at the rim: off the wheel's edge or beside it. */
    private float rimAngle(Vector3fc palm) {
        Vector3f local = toWheel.transform(new Vector3f(palm).sub(middle));
        float along = local.x;
        float up = local.y;
        float out = local.z;
        float round = Mth.sqrt(up * up + out * out);
        if (Math.abs(along) > WHEEL_HALF.x() + RIM_BESIDE || round < WHEEL_HALF.y() - RIM_INSIDE || round > WHEEL_HALF.y() + RIM_OUTSIDE) {
            return Float.NaN;
        }
        return (float) Math.atan2(out, up);
    }

    private static float wrap(float radians) {
        return Mth.wrapDegrees(radians * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    /** A grip on the wheel by a free tracked hand at its rim takes hold of it; false when no such hand is there. */
    private boolean holdWheel(StationView view) {
        if (phase != Phase.IDLE) {
            return false;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            boolean free = view.trackedHand(hand).map(tracked -> tracked.closed() && tracked.stack().isEmpty()
                    && !Float.isNaN(rimAngle(tracked.position()))).orElse(false);
            if (free) {
                cranking = hand;
                crankAngle = Float.NaN;
                grindingTime = 0.0F;
                glints = enchanted(view);
                return true;
            }
        }
        return false;
    }

    /** The hand let go of the wheel: the stacks come off the stone, the turn so far stays where it is. */
    private void letGoOfWheel(StationView view) {
        grindingTime = 0.0F;
        pressedByHand = false;
        cranking = null;
        crankAngle = Float.NaN;
        held(view, HELD_OFF, LET_GO);
    }

    private static boolean enchanted(StationView view) {
        GrindstoneMenu menu = grindstone(view);
        return menu != null && (menu.getSlot(0).getItem().isEnchanted() || menu.getSlot(1).getItem().isEnchanted()
                || menu.getSlot(0).getItem().is(Items.ENCHANTED_BOOK) || menu.getSlot(1).getItem().is(Items.ENCHANTED_BOOK));
    }

    /** The palm is at the rim this far inside the wheel's edge, this far out of it, and this far beside its faces, in pixels. */
    private static final float RIM_INSIDE = 3.0F;
    private static final float RIM_OUTSIDE = 3.0F;
    private static final float RIM_BESIDE = 2.5F;
    /** A turn of the wheel by hand slower than this (radians a second) grinds nothing; at this speed it is felt in full. */
    private static final float HAND_GRIND_SECONDS = 3.0F;
    private static final float TOOL_REACH = 2.5F;
    private static final float TOOL_SPIN = 510.0F;
    private static final float PIECE_REACH = 4.0F;
    private static final float CRANK_SLOWEST = 0.8F;
    private static final float CRANK_FULL = 6.0F;
    private static final float CRANK_FEEL_EVERY = 0.05F;

    /** A click on the wheel or on the result: a grind, or after the one under way; with nothing to make, a quarter turn. */
    private void grind(StationView view, boolean all) {
        if (phase == Phase.PRESSING || phase == Phase.GRINDING) {
            if (!all && !grindAll) {
                queued = Math.min(MOST_QUEUED, queued + 1);
            }
            return;
        }
        if (!canTake(view, all)) {
            spun += 90.0F;
            view.node(WHEEL).ifPresent(node -> node.rotateTo(pitch + spun, yaw, 0.0F, NUDGE));
            play(view, SoundEvents.GRINDSTONE_USE, WHEEL, 0.12F, 1.4F);
            return;
        }
        begin(view, all);
    }

    private void begin(StationView view, boolean all) {
        grindAll = all;
        glints = false;
        GrindstoneMenu menu = grindstone(view);
        if (menu != null) {
            glints = menu.getSlot(0).getItem().isEnchanted() || menu.getSlot(1).getItem().isEnchanted()
                    || menu.getSlot(0).getItem().is(Items.ENCHANTED_BOOK) || menu.getSlot(1).getItem().is(Items.ENCHANTED_BOOK);
        }
        held(view, TOUCH_OFF, PRESS);
        to(Phase.PRESSING);
        if (menu != null && !inHand) {
            // The player's model holds what is ground to the stone: the first piece there is.
            inHand = view.holdNode(INPUTS[menu.getSlot(0).hasItem() ? 0 : 1]);
        }
    }

    /** The touch: the vanilla click on the result; the stacks shake against the stone, the arm moves. */
    private void take(StationView view) {
        MenuAccess menu = view.menu();
        if (menu != null && canTake(view, grindAll)) {
            menu.click(RESULT_SLOT, 0, grindAll ? ClickType.QUICK_MOVE : ClickType.PICKUP);
        }
        for (String id : INPUTS) {
            view.node(id).ifPresent(node -> node.shake(0.2F, TURN - TAKE_AT));
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.swing(InteractionHand.MAIN_HAND, false);
        }
    }

    /** Sparks off the stone where the stacks touch it, thrown along the turning rim; glints rise while enchantments come off. */
    private void sparks(StationView view) {
        var random = view.level().getRandom();
        for (int i = 0; i < INPUTS.length; i++) {
            if (view.state().getItem(SlotRef.of(INPUT, i)).isEmpty() && !taken) {
                continue;
            }
            Vector3f at = touch(i, TOUCH_OFF);
            // Thrown off along the turning rim: towards the camera before the wheel, down and out beside it.
            Vector3f flight = faceOn ? new Vector3f((i == 0 ? 6.0F : -6.0F), -6.0F, (random.nextFloat() - 0.5F) * 6.0F)
                    : new Vector3f((random.nextFloat() - 0.5F) * 6.0F, -6.0F, -8.0F);
            view.spawnParticles(DiegesisParticles.SPARK, at, flight, 5.0F, 2, SPARK_COLOR);
            if (glints) {
                view.spawnParticles(DiegesisParticles.GLINT, at, new Vector3f(0.0F, 3.0F, -1.0F), 2.0F, 1, GLINT_COLOR);
            }
        }
    }

    /** Whether a grind now takes something: a result, and room for it on the cursor (plain click) or anywhere (shift). */
    private boolean canTake(StationView view, boolean all) {
        GrindstoneMenu menu = grindstone(view);
        if (menu == null) {
            return false;
        }
        ItemStack made = menu.getSlot(RESULT_SLOT).getItem();
        if (made.isEmpty()) {
            return false;
        }
        if (all) {
            return true;
        }
        ItemStack held = menu.getCarried();
        return held.isEmpty()
                || ItemStack.isSameItemSameComponents(held, made) && held.getCount() + made.getCount() <= held.getMaxStackSize();
    }

    private void to(Phase next) {
        phase = next;
        phaseTime = 0.0F;
    }

    @Override
    public void onEvent(StationView view, SceneEvent event) {
        if (event instanceof SceneEvent.Click click && (WHEEL.equals(click.node()) || RESULT.equals(click.node()))) {
            if (view.trackedHand().isPresent()) {
                if (cranking == null) {
                    holdWheel(view);
                }
            } else {
                grind(view, Screen.hasShiftDown());
            }
        }
    }

    /** A stack in the hand: the grind puts the result onto it when it can; nothing else happens to it on the wheel. */
    @Override
    public boolean onItemClick(StationView view, String node, ItemStack stack, int button, boolean shift) {
        if (WHEEL.equals(node) || RESULT.equals(node)) {
            if (view.trackedHand().isEmpty()) {
                grind(view, shift);
            }
            return true;
        }
        return false;
    }

    private static GrindstoneMenu grindstone(StationView view) {
        MenuAccess menu = view.menu();
        return menu != null && menu.handle() instanceof GrindstoneMenu grindstone ? grindstone : null;
    }

    private static void play(StationView view, SoundEvent sound, String node, float volume, float pitch) {
        float scaled = volume * VanillaConfig.soundVolume();
        if (scaled > 0.0F) {
            view.playSound(sound, view.node(node).isPresent() ? node : null, scaled, pitch);
        }
    }
}
