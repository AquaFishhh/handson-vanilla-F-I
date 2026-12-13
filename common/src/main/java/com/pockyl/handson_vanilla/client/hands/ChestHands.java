package com.pockyl.handson_vanilla.client.hands;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.motion.HandMotion;
import com.pockyl.diegesis.api.client.motion.WorldHooks;
import com.pockyl.handson_vanilla.client.hands.MotionConfig.Kind;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleFunction;

/**
 * Chests, barrels and shulker boxes: the hand takes the lid and lifts it, is in there for as long as it is open, and shuts it at the
 * end. The chest's screen comes and goes as ever; the lid waits for the hand.
 */
final class ChestHands {
    private static final String TOUCH = BlockHands.TOUCH;
    /** The game's event of a block that is open for so many players. */
    private static final int OPEN_COUNT = 1;
    /** One who goes (blocks) or turns (degrees) so far has left what they opened. */
    private static final double LEFT = 0.5;
    private static final float TURNED = 25.0F;
    /** A chest's lid, pixels: its hinge over the floor and behind the middle, its length, and where the hand has its front. */
    private static final double HINGE_UP = 9.0;
    private static final double HINGE_BACK = 7.0;
    private static final double LID = 14.0;
    private static final double HOLD = 1.5;

    /** What is open by a hand, by its block. */
    private static final Map<BlockPos, Opened> OPEN = new HashMap<>();

    /** How far (degrees) the hand goes with a lid: it sets it going, and meets it as it falls. */
    private static final double WITH_LID = 22.0;

    /** Where the hand is: 0 on the shut lid, 1 as far as it goes with it, 2 within what is open. And the way the lid looks. */
    private record Grip(DoubleFunction<Vec3> way, Direction face, boolean inside) {
        static Grip of(DoubleFunction<Vec3> lid, Vec3 inside, double wide, Direction face) {
            return new Grip(share -> share <= 1.0 ? lid.apply(share) : lid.apply(1.0).lerp(stir(inside, wide), share - 1.0), face, true);
        }
    }

    private static final class Opened {
        /** Not kept from being forgotten: what is left open when a world is left stays in the list. */
        private final WeakReference<AbstractClientPlayer> player;
        final InteractionHand hand;
        final BlockPos pos;
        final BlockState state;
        final Vec3 at;
        final Vec3 stood;
        final float looked;
        /** Whether it did open: a locked chest does not. */
        boolean open;

        Opened(AbstractClientPlayer player, InteractionHand hand, BlockPos pos, BlockState state, Vec3 at) {
            this.player = new WeakReference<>(player);
            this.hand = hand;
            this.pos = pos;
            this.state = state;
            this.at = at;
            stood = player.position();
            looked = player.getYRot();
        }

        AbstractClientPlayer player() {
            return player.get();
        }

        boolean isNear() {
            AbstractClientPlayer player = player();
            return player != null && !player.isRemoved() && player.position().distanceToSqr(stood) < LEFT * LEFT
                    && player.level().getBlockState(pos).is(state.getBlock());
        }

        /** Whether the player is still at it: the own one has its screen, another has not moved. */
        boolean isBusy() {
            AbstractClientPlayer player = player();
            return player != null && player == Minecraft.getInstance().player ? player.containerMenu != player.inventoryMenu
                    : OPEN.get(pos) == this && isNear() && Math.abs(Mth.wrapDegrees(player.getYRot() - looked)) < TURNED;
        }
    }

    private ChestHands() {
    }

    static void init() {
        // Another's lid is heard a moment before it is known to move.
        WorldHooks.holdSounds(() -> MotionConfig.isOn(Kind.CHESTS), SoundEvents.CHEST_OPEN, SoundEvents.CHEST_CLOSE,
                SoundEvents.ENDER_CHEST_OPEN, SoundEvents.ENDER_CHEST_CLOSE, SoundEvents.BARREL_OPEN, SoundEvents.BARREL_CLOSE,
                SoundEvents.SHULKER_BOX_OPEN, SoundEvents.SHULKER_BOX_CLOSE);
        BlockHands.onClick(state -> isLidded(state.getBlock()) || state.getBlock() instanceof BarrelBlock, (player, hand, hit, state) -> {
            BlockPos pos = hit.getBlockPos();
            if (!isBlocked(player.level(), pos, state) && open(player, hand, pos, state, hit.getLocation())) {
                BlockHands.clicked(pos);
            }
        });
        WorldHooks.onBlockEvent(state -> isLidded(state.getBlock()), (level, pos, state, type, data) -> {
            if (type == OPEN_COUNT) {
                changed(level, pos, state, data > 0);
            }
        });
        WorldHooks.onBlockChange((before, now) -> before.getBlock() instanceof BarrelBlock && now.is(before.getBlock())
                && before.getValue(BarrelBlock.OPEN) != now.getValue(BarrelBlock.OPEN),
                (level, pos, before, now) -> changed(level, pos, before, now.getValue(BarrelBlock.OPEN)));
    }

    private static boolean isLidded(Block block) {
        return block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock;
    }

    /** Whether it does not open, as far as the client can tell: a block or a cat on it. */
    static boolean isBlocked(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ShulkerBoxBlock) {
            return level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box
                    && box.getAnimationStatus() == ShulkerBoxBlockEntity.AnimationStatus.CLOSED
                    && !level.noCollision(Shulker.getProgressDeltaAabb(1.0F, state.getValue(ShulkerBoxBlock.FACING), 0.0F, 0.5F).move(pos).deflate(1.0E-6));
        }
        if (state.getBlock() instanceof ChestBlock) {
            BlockPos other = other(pos, state);
            return ChestBlock.isChestBlockedAt(level, pos) || other != null && ChestBlock.isChestBlockedAt(level, other);
        }
        return state.getBlock() instanceof EnderChestBlock && level.getBlockState(pos.above()).isRedstoneConductor(level, pos.above());
    }

    /** The other half of a double chest; null when there is none. */
    private static BlockPos other(BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? pos.relative(ChestBlock.getConnectedDirection(state)) : null;
    }

    /** What the server says of it: it is opened (once more), or nobody has it open any longer. */
    private static void changed(ClientLevel level, BlockPos at, BlockState state, boolean opened) {
        BlockPos pos = at.immutable();
        if (!opened) {
            shut(pos);
            return;
        }
        BlockPos other = other(pos, state);
        for (Opened each : OPEN.values()) {
            if (each.pos.equals(pos) || each.pos.equals(other)) {
                each.open = true;
            }
        }
        WorldHooks.byPlayer(level, pos, (player, hand) -> {
            boolean has = OPEN.values().stream().anyMatch(each -> each.player() == player && each.isNear()
                    && (each.pos.equals(pos) || each.pos.equals(other)));
            if (!has && !BlockHands.answers(player, pos) && open(player, hand, pos, state, BlockHands.aim(player, pos, state).point())) {
                OPEN.get(pos).open = true;
            }
        });
    }

    private static boolean open(AbstractClientPlayer player, InteractionHand click, BlockPos at, BlockState state, Vec3 touched) {
        BlockPos pos = at.immutable();
        if (player == Minecraft.getInstance().player && (StorageStations.works(pos, state) || StorageStations.desktopStorage(player, pos, state))) {
            return false;
        }
        InteractionHand hand = BlockHands.free(player, click);
        Opened opened = new Opened(player, hand, pos, state, touched);
        Grip grip = grip(opened, true);
        HandMotion motion = motion(opened, "lid_open", grip);
        if (motion == null) {
            return false;
        }
        if (grip.inside) {
            motion.stays(opened::isBusy, () -> {
                if (player == Minecraft.getInstance().player) {
                    shut(pos);
                } else {
                    OPEN.remove(pos, opened);
                }
            });
        }
        if (!motion.play()) {
            return false;
        }
        OPEN.values().removeIf(each -> each.player() == player || each.player() == null || each.player().isRemoved());
        OPEN.put(pos, opened);
        return true;
    }

    private static void shut(BlockPos pos) {
        Opened opened = OPEN.get(pos);
        if (opened == null || !opened.open) {
            return;
        }
        OPEN.remove(pos);
        if (opened.isNear()) {
            HandMotion motion = motion(opened, "lid_shut", grip(opened, false));
            if (motion != null) {
                motion.play();
            }
        }
    }

    private static HandMotion motion(Opened opened, String clip, Grip grip) {
        BlockState drawn = opened.player().level().getBlockState(opened.pos);
        HandMotion motion = BlockHands.motion(Kind.CHESTS, clip, opened.player(), opened.hand, opened.state, grip.way.apply(0.0), grip.face);
        if (motion == null) {
            return null;
        }
        // Behind a screen the view keeps still. The lid waits for the hand: its event, or for a barrel its look.
        // A chest's lid takes its time to fall, so it is let go before the hand is there to meet it; a barrel's is shut at once.
        String until = clip.equals("lid_shut") && opened.state.getBlock() instanceof BarrelBlock ? "there" : TOUCH;
        motion.camera(0.0F).moves(grip.way).sounds(until).look(opened.pos, state -> drawn, until);
        BlockPos other = other(opened.pos, opened.state);
        if (other != null) {
            motion.look(other, state -> state, TOUCH);
        }
        return motion;
    }

    // ------------------------------------------------------------------------------------------------ where the hand goes

    private static Vec3 normal(Direction direction) {
        return Vec3.atLowerCornerOf(direction.getNormal());
    }

    /** Where the hand goes to what it {@code opens}, or shuts. */
    private static Grip grip(Opened opened, boolean opens) {
        Vec3 middle = Vec3.atCenterOf(opened.pos);
        Vec3 from = opened.player().position().subtract(middle);
        if (opened.state.getBlock() instanceof AbstractChestBlock) {
            return chest(opened, middle, from, opens);
        }
        if (opened.state.getBlock() instanceof ShulkerBoxBlock) {
            return box(opened, middle, from);
        }
        Direction facing = opened.state.getValue(BarrelBlock.FACING);
        Vec3 out = normal(facing);
        Vec3 eyes = opened.player().getEyePosition().subtract(middle);
        if (eyes.dot(out) < 0.5) {
            // Its lid is out of reach.
            Vec3 at = opened.at;
            return new Grip(share -> at, opened.player().getDirection().getOpposite(), false);
        }
        Vec3 lid = middle.add(out.scale(0.5));
        Vec3 near = lid.add(towards(facing, from).scale(0.25));
        return Grip.of(share -> near, lid, 0.05, facing);
    }

    private static Grip chest(Opened opened, Vec3 middle, Vec3 from, boolean opens) {
        Direction front = opened.state.getValue(HorizontalDirectionalBlock.FACING);
        Vec3 out = normal(front);
        Vec3 across = normal(front.getClockWise());
        double side = Mth.clamp(opened.at.subtract(middle).dot(across), -0.28, 0.28);
        Vec3 floor = middle.add(across.scale(side)).add(0.0, -0.5, 0.0);
        boolean behind = from.dot(out) < -0.3;
        if (behind && opens) {
            // From behind, the lid comes towards the hand: it only sets it going.
            Vec3 top = floor.add(out.scale(-0.1)).add(0.0, 0.88, 0.0);
            return new Grip(share -> top, Direction.UP, false);
        }
        Vec3 inside = floor.add(across.scale(-side * 0.4)).add(out.scale(0.12)).add(0.0, 0.6, 0.0);
        return Grip.of(share -> {
            // A lid that does not give (a locked chest's) keeps the hand where it is.
            double turn = Math.toRadians(Math.min(WITH_LID * share, 90.0 * openness(opened)));
            double sin = Math.sin(turn);
            double cos = Math.cos(turn);
            return floor.add(out.scale((LID * cos - HOLD * sin - HINGE_BACK) / 16.0)).add(0.0, (HINGE_UP + LID * sin + HOLD * cos) / 16.0, 0.0);
        }, inside, 0.07, front);
    }

    private static Grip box(Opened opened, Vec3 middle, Vec3 from) {
        Direction facing = opened.state.getValue(ShulkerBoxBlock.FACING);
        Vec3 out = normal(facing);
        Vec3 near = towards(facing, from);
        Vec3 rim = middle.add(near.scale(0.46)).add(out.scale(0.3));
        Vec3 inside = middle.add(near.scale(0.25)).add(out.scale(0.2));
        return Grip.of(share -> rim.add(out.scale(0.5 * Math.min(share, openness(opened)))), inside, 0.05, facing);
    }

    /** The side of a block, round the axis it faces along, that looks to a player. */
    private static Vec3 towards(Direction facing, Vec3 from) {
        Direction best = null;
        for (Direction side : Direction.values()) {
            if (side.getAxis() != facing.getAxis() && (best == null || from.dot(normal(side)) > from.dot(normal(best)))) {
                best = side;
            }
        }
        return normal(best);
    }

    /** A hand that looks for something there. */
    private static Vec3 stir(Vec3 at, double wide) {
        double time = Util.getMillis() / 1000.0;
        return at.add(Math.sin(time * 1.7) * wide, Math.sin(time * 2.3 + 1.0) * wide * 0.4, Math.sin(time * 1.3 + 2.0) * wide);
    }

    /** How far the lid is drawn open, 0 to 1. */
    private static double openness(Opened opened) {
        Level level = opened.player().level();
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        if (level.getBlockEntity(opened.pos) instanceof ShulkerBoxBlockEntity box) {
            return box.getProgress(partialTick);
        }
        BlockPos other = other(opened.pos, opened.state);
        double open = Math.max(lid(level, opened.pos, partialTick), other == null ? 0.0 : lid(level, other, partialTick));
        // As the game's chests are drawn.
        return 1.0 - Math.pow(1.0 - open, 3.0);
    }

    private static double lid(Level level, BlockPos pos, float partialTick) {
        return level.getBlockEntity(pos) instanceof LidBlockEntity lid ? lid.getOpenNess(partialTick) : 0.0;
    }
}
