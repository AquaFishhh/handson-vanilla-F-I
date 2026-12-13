package com.pockyl.handson_vanilla.client.hands;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.MenuBinding;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.HandProps;
import com.pockyl.diegesis.impl.client.hands.HandTray;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandsSession;
import com.pockyl.handson_vanilla.HandsOnVanilla;
import com.pockyl.handson_vanilla.client.VanillaConfig;
import com.pockyl.handson_vanilla.mixin.StorageSessionInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Opens vanilla container menus by a grip and displays their slots at the container. */
public final class StorageStations {
    private static final String ITEMS = "items";
    private static final double GRIP_RADIUS = 0.21;
    private static final double LIFT_DISTANCE = 0.17;
    private static final double PULL_DISTANCE = 0.15;
    private static final boolean[] wasClosed = new boolean[InteractionHand.values().length];
    private static final Grab[] grabs = new Grab[InteractionHand.values().length];
    private static LocalPlayer owner;
    private static BlockPos opening;
    private static final Map<BlockPos, ReleasedLid> released = new HashMap<>();

    private record ReleasedLid(float openness, long tick) {
    }

    private enum Kind {
        CHEST, BARREL, SHULKER
    }

    private enum Mouth {
        SIDE("side"), TOP("top"), BOTTOM("bottom");

        private final String path;

        Mouth(String path) {
            this.path = path;
        }

        boolean matches(Direction facing) {
            return switch (this) {
                case SIDE -> facing.getAxis().isHorizontal();
                case TOP -> facing == Direction.UP;
                case BOTTOM -> facing == Direction.DOWN;
            };
        }
    }

    private record Handle(Kind kind, BlockPos pos, BlockState state, Direction facing, boolean closing) {
    }

    private record Grab(Handle lid, Vec3 start, float openness, boolean acted) {
    }

    private StorageStations() {
    }

    public static void register() {
        var single = HandsOnVanilla.id("storage_chest");
        Diegesis.station(single).blocks(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.ENDER_CHEST)
                .when(state -> !(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
                .orientation(StationType.Orientation.BLOCK)
                .schema(StationSchema.builder().slots(ITEMS, 27).build())
                .menu(MenuBinding.of(MenuType.GENERIC_9x3).slots(ITEMS, 0, 27).build())
                .openWhen(StorageStations::opens)
                .register();
        DiegesisClient.registerBehavior(single, view -> new Contents(Kind.CHEST));

        var doubleChest = HandsOnVanilla.id("storage_double_chest");
        Diegesis.station(doubleChest).blocks(Blocks.CHEST, Blocks.TRAPPED_CHEST)
                .when(state -> state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
                .anchor((level, pos, state) -> chestAnchor(pos, state))
                .orientation(StationType.Orientation.BLOCK)
                .schema(StationSchema.builder().slots(ITEMS, 54).build())
                .menu(MenuBinding.of(MenuType.GENERIC_9x6).slots(ITEMS, 0, 54).build())
                .openWhen(StorageStations::opens)
                .register();
        DiegesisClient.registerBehavior(doubleChest, view -> new Contents(Kind.CHEST));

        for (Mouth mouth : Mouth.values()) {
            registerMouth(Kind.BARREL, mouth, MenuType.GENERIC_9x3);
            registerMouth(Kind.SHULKER, mouth, MenuType.SHULKER_BOX);
        }
    }

    private static void registerMouth(Kind kind, Mouth mouth, MenuType<?> menu) {
        String path = (kind == Kind.BARREL ? "storage_barrel_" : "storage_shulker_") + mouth.path;
        var id = HandsOnVanilla.id(path);
        var station = Diegesis.station(id)
                .when(state -> mouth.matches(facing(kind, state)))
                .orientation(mouth == Mouth.SIDE ? StationType.Orientation.BLOCK : StationType.Orientation.PLAYER)
                .schema(StationSchema.builder().slots(ITEMS, 27).build())
                .menu(MenuBinding.of(menu).slots(ITEMS, 0, 27).build())
                .openWhen(StorageStations::opens);
        if (kind == Kind.BARREL) {
            station.blocks(Blocks.BARREL).hidesBlock();
        } else {
            station.blocks(() -> BuiltInRegistries.BLOCK.stream().filter(ShulkerBoxBlock.class::isInstance).toList());
        }
        station.register();
        DiegesisClient.registerBehavior(id, view -> new Contents(kind));
    }

    private static boolean opens(Player player, BlockPos pos, BlockState state) {
        return (!Hands.isActive() || pos.equals(opening)) && accessible(player.level(), pos, state);
    }

    static boolean desktopStorage(Player player, BlockPos pos, BlockState state) {
        BlockPos main = anchor(pos, state);
        boolean itemUse = player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty());
        return !Hands.isVr() && !itemUse && accessible(player.level(), main, player.level().getBlockState(main));
    }

    private static boolean accessible(Level level, BlockPos pos, BlockState state) {
        Kind kind = enabledKind(state);
        if (kind == null || ChestHands.isBlocked(level, pos, state)) {
            return false;
        }
        if (kind == Kind.BARREL) {
            Direction out = facing(kind, state);
            BlockPos neighbor = pos.relative(out);
            return !level.getBlockState(neighbor).isFaceSturdy(level, neighbor, out.getOpposite());
        }
        return true;
    }

    private static BlockPos chestAnchor(BlockPos pos, BlockState state) {
        return state.getValue(ChestBlock.TYPE) == ChestType.LEFT ? pos.relative(ChestBlock.getConnectedDirection(state)) : pos;
    }

    private static BlockPos anchor(BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ChestBlock ? chestAnchor(pos, state) : pos;
    }

    /** The old simulated hand animation must leave a locally worked container to the tracked hands. */
    static boolean works(BlockPos at, BlockState state) {
        BlockPos main = anchor(at, state);
        if (main.equals(opening)) {
            return true;
        }
        var station = HandsSession.openAt(main);
        return station != null && station.type().id().getNamespace().equals(HandsOnVanilla.MOD_ID)
                && station.type().id().getPath().startsWith("storage_");
    }

    public static boolean ownsGrip(InteractionHand hand) {
        return Minecraft.getInstance().player == owner && owner != null && Hands.isActive() && !Hands.isPaused()
                && (grabs[hand.ordinal()] != null || BarrelLids.owns(hand));
    }

    public static boolean wantsGrip(InteractionHand side) {
        LocalPlayer player = Minecraft.getInstance().player;
        HandPose palm = Hands.pose(side);
        return player != null && palm != null && (ownsGrip(side) || available(player, palm) && (BarrelLids.inReach(palm) || handleAt(player, palm.position()) != null));
    }

    private static boolean available(LocalPlayer player, HandPose palm) {
        InteractionHand side = palm.hand();
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && !player.isSecondaryUseActive()
                && !HandProps.holds(side) && HandsSession.held(side) == null && !HandTray.hasStackAt(player, palm);
    }

    public static void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        BarrelLids.tick(player);
        if (player != owner || player == null || !Hands.isActive() || Hands.isPaused()) {
            owner = player;
            released.clear();
            Arrays.fill(grabs, null);
            Arrays.fill(wasClosed, true);
            return;
        }
        released.values().removeIf(lid -> player.level().getGameTime() - lid.tick() >= 7);
        for (InteractionHand hand : InteractionHand.values()) {
            int side = hand.ordinal();
            boolean closed = Hands.isClosed(hand);
            boolean pressed = closed && !wasClosed[side];
            wasClosed[side] = closed;
            HandPose palm = Hands.pose(hand);
            if (!closed || palm == null) {
                Grab held = grabs[side];
                if (held != null && palm != null && held.lid().kind() != Kind.BARREL) {
                    released.put(held.lid().pos(), new ReleasedLid(openness(held, palm), player.level().getGameTime()));
                }
                grabs[side] = null;
                continue;
            }
            if (pressed && available(player, palm) && !BarrelLids.grab(palm)) {
                Handle target = handleAt(player, palm.position());
                if (target != null) {
                    float openness = actualOpenness(target, player.level());
                    grabs[side] = new Grab(target, palm.position(), openness, false);
                }
            }
            Grab held = grabs[side];
            if (held != null && !held.acted()) {
                move(player, palm, held);
            }
        }
    }

    private static void move(LocalPlayer player, HandPose palm, Grab held) {
        Handle lid = held.lid();
        Vec3 delta = palm.position().subtract(held.start());
        double travel = lid.kind() == Kind.CHEST ? delta.y : delta.dot(normal(lid.facing()));
        double goal = lid.kind() == Kind.CHEST ? LIFT_DISTANCE : PULL_DISTANCE;
        if ((lid.closing() ? -travel : travel) < goal) {
            return;
        }
        grabs[palm.hand().ordinal()] = new Grab(lid, held.start(), held.openness(), true);
        BlockState now = player.level().getBlockState(lid.pos());
        if (!sameContainer(lid.state(), now) || !player.canInteractWithBlock(lid.pos(), 0.0)) {
            return;
        }
        if (lid.closing()) {
            closeByLid(lid.pos());
        } else if (!HandsSession.isOpen(lid.pos()) && accessible(player.level(), lid.pos(), now)) {
            opening = lid.pos();
            try {
                if (DiegesisClientRuntime.openByHand(player, lid.pos()) && lid.kind() == Kind.BARREL) {
                    BarrelLids.pulled(lid.pos(), lid.facing(), palm, delta);
                }
            } finally {
                opening = null;
            }
        }
    }

    static void closeByLid(BlockPos pos) {
        var station = HandsSession.openAt(pos);
        if (station != null && storage(station)) {
            StorageSessionInvoker.handson_vanilla$leaveOne(station, true);
        }
    }

    private static boolean storage(StationView view) {
        return view.type().id().getNamespace().equals(HandsOnVanilla.MOD_ID) && view.type().id().getPath().startsWith("storage_");
    }

    public static boolean drawsInterior(Level level, BlockPos pos, BlockState state) {
        if (level != Minecraft.getInstance().level) {
            return false;
        }
        BlockPos at = anchor(pos, state);
        StationView tracked = HandsSession.openAt(at);
        if (tracked != null && tracked.isFocused() && storage(tracked)) {
            return true;
        }
        return DiegesisClient.focusedStation().filter(view -> view.pos().equals(at) && view.isFocused() && storage(view)).isPresent();
    }

    /** The native renderer still owns textures and its final server-driven resting pose. */
    public static float lidOpenness(Level level, BlockPos pos, BlockState state, float actual, float partialTick) {
        if (level == null || level != Minecraft.getInstance().level || owner != Minecraft.getInstance().player) {
            return actual;
        }
        BlockPos at = anchor(pos, state);
        for (int i = 0; i < grabs.length; i++) {
            Grab held = grabs[i];
            if (held != null && held.lid().pos().equals(at) && sameContainer(held.lid().state(), level.getBlockState(at))) {
                HandPose palm = Hands.pose(InteractionHand.values()[i]);
                if (palm != null && Hands.isClosed(palm.hand())) {
                    return openness(held, palm);
                }
            }
        }
        ReleasedLid previous = released.get(at);
        if (previous == null) {
            return actual;
        }
        float blend = Mth.clamp((level.getGameTime() - previous.tick() + partialTick) / 6.0F, 0.0F, 1.0F);
        return Mth.lerp(blend, previous.openness(), actual);
    }

    private static float actualOpenness(Handle lid, Level level) {
        if (lid.kind() == Kind.CHEST) {
            return (float) chestOpen(level, lid.pos(), lid.state());
        }
        if (lid.kind() == Kind.SHULKER && level.getBlockEntity(lid.pos()) instanceof ShulkerBoxBlockEntity box) {
            return box.getProgress(1.0F);
        }
        return 0.0F;
    }

    private static float openness(Grab held, HandPose palm) {
        Vec3 travel = palm.position().subtract(held.start());
        if (held.lid().kind() != Kind.CHEST) {
            return Mth.clamp(held.openness() + (float) travel.dot(normal(held.lid().facing())) * 2.0F, 0.0F, 1.0F);
        }
        // Project the hand on the hinge's cross section, keeping the grip on the arc of the lid.
        double angle = held.openness() * Mth.HALF_PI;
        double radius = 14.0 / 16.0;
        double up = Math.sin(angle) * radius + travel.y;
        double forward = Math.cos(angle) * radius + travel.dot(normal(held.lid().facing()));
        double moved = Math.atan2(up, forward);
        if (travel.y < 0.0) {
            moved = Math.min(moved, Math.asin(Mth.clamp(up / radius, 0.0, 1.0)));
        }
        return (float) Mth.clamp(moved / Mth.HALF_PI, 0.0, 1.0);
    }

    private static boolean sameContainer(BlockState before, BlockState now) {
        return before.getBlock() instanceof BarrelBlock
                ? now.is(before.getBlock()) && now.getValue(BarrelBlock.FACING) == before.getValue(BarrelBlock.FACING)
                : before == now;
    }

    private static Handle handleAt(LocalPlayer player, Vec3 palm) {
        Level level = player.level();
        BlockPos at = BlockPos.containing(palm);
        Handle nearest = null;
        double distance = GRIP_RADIUS * GRIP_RADIUS;
        for (BlockPos candidate : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 0, 1))) {
            BlockState block = level.getBlockState(candidate);
            Kind kind = enabledKind(block);
            if (kind == null) {
                continue;
            }
            BlockPos main = anchor(candidate, block).immutable();
            BlockState state = level.getBlockState(main);
            if (!state.is(block.getBlock()) || !player.canInteractWithBlock(main, 0.0)) {
                continue;
            }
            boolean closing = works(main, state);
            if (closing && kind == Kind.BARREL || !closing && !accessible(level, main, state)) {
                continue;
            }
            Direction facing = facing(kind, state);
            Vec3 point = contact(kind, level, main, state, palm, facing);
            double distanceToGrip = palm.distanceToSqr(point);
            if (distanceToGrip <= distance) {
                distance = distanceToGrip;
                nearest = new Handle(kind, main, state, facing, closing);
            }
        }
        return nearest;
    }

    private static Kind enabledKind(BlockState state) {
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.ENDER_CHEST)) {
            return VanillaConfig.chestStorage() ? Kind.CHEST : null;
        }
        if (state.is(Blocks.BARREL)) {
            return VanillaConfig.barrelStorage() ? Kind.BARREL : null;
        }
        return state.getBlock() instanceof ShulkerBoxBlock && VanillaConfig.shulkerStorage() ? Kind.SHULKER : null;
    }

    private static Direction facing(Kind kind, BlockState state) {
        return switch (kind) {
            case CHEST -> state.getValue(HorizontalDirectionalBlock.FACING);
            case BARREL -> state.getValue(BarrelBlock.FACING);
            case SHULKER -> state.getValue(ShulkerBoxBlock.FACING);
        };
    }

    private static Vec3 contact(Kind kind, Level level, BlockPos pos, BlockState state, Vec3 palm, Direction facing) {
        Vec3 center = pos.getCenter();
        Vec3 out = normal(facing);
        if (kind == Kind.CHEST) {
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                center = center.add(normal(ChestBlock.getConnectedDirection(state)).scale(0.5));
            }
            double angle = Mth.HALF_PI * chestOpen(level, pos, state);
            return center.add(out.scale((14.0 * Math.cos(angle) - 7.0) / 16.0))
                    .add(0.0, (9.5 + 14.0 * Math.sin(angle)) / 16.0 - 0.5, 0.0);
        }
        if (kind == Kind.BARREL) {
            return center.add(out.scale(0.5));
        }
        float open = level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box ? box.getProgress(1.0F) : 0.0F;
        Vec3 plane = center.add(out.scale(0.35 + open * 0.5));
        Vec3 across = palm.subtract(plane);
        across = across.subtract(out.scale(across.dot(out)));
        return plane.add(across.lengthSqr() < 0.01 ? Vec3.ZERO : across.normalize().scale(0.44));
    }

    private static double chestOpen(Level level, BlockPos pos, BlockState state) {
        float open = level.getBlockEntity(pos) instanceof LidBlockEntity lid ? lid.getOpenNess(1.0F) : 0.0F;
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))) instanceof LidBlockEntity other) {
            open = Math.max(open, other.getOpenNess(1.0F));
        }
        return 1.0 - Math.pow(1.0 - open, 3.0);
    }

    private static Vec3 normal(Direction direction) {
        return Vec3.atLowerCornerOf(direction.getNormal());
    }

    private static final class Contents implements StationBehavior {
        private final Kind kind;

        Contents(Kind kind) {
            this.kind = kind;
        }

        @Override
        public void onSceneReady(StationView view) {
            show(view, view.isFocused());
        }

        @Override
        public void onOpen(StationView view) {
            show(view, true);
            if (kind == Kind.BARREL) {
                BarrelLids.opened(view);
            }
        }

        @Override
        public void onClose(StationView view) {
            show(view, false);
            if (kind == Kind.BARREL) {
                BarrelLids.closed(view);
            }
        }

        @Override
        public void frame(StationView view, float deltaSeconds) {
            if (kind == Kind.BARREL) {
                BarrelLids.draw(view);
            }
        }

        @Override
        public boolean holdsBlock(StationView view) {
            return kind == Kind.BARREL && BarrelLids.returning(view);
        }

        private void show(StationView view, boolean open) {
            if (kind != Kind.BARREL) {
                view.node("interior").ifPresent(node -> node.setVisible(open));
            }
            view.node("slots").ifPresent(node -> node.setVisible(open));
            view.node("second").ifPresent(node -> node.setVisible(open));
        }
    }
}
