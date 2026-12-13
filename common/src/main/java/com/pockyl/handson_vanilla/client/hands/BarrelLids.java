package com.pockyl.handson_vanilla.client.hands;

import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.Hands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** A barrel's own lid, moving in the world while its vanilla menu is open. */
final class BarrelLids {
    private static final double CAP_RADIUS = 0.45;
    private static final double CAP_THICKNESS = 0.066;
    private static final double SNAP_DISTANCE = 0.24;
    private static final int RETURN_TICKS = 10;
    private static final Map<BlockPos, Lid> lids = new HashMap<>();
    private static Level level;

    private enum Motion {
        HELD, SLIDING, AIRBORNE, RESTING, RETURNING, SEATED
    }

    private static final class Lid {
        final BlockPos barrel;
        final Direction facing;
        final Vec3 seat;
        final Quaternionf seatedTurn;
        Vec3 at;
        Vec3 before;
        Quaternionf turn;
        Quaternionf beforeTurn;
        Vec3 velocity = Vec3.ZERO;
        Motion motion = Motion.SEATED;
        InteractionHand hand;
        Vector3f grip = new Vector3f();
        Quaternionf gripTurn = new Quaternionf();
        Vec3 start;
        Vec3 end;
        Quaternionf startTurn;
        Quaternionf endTurn;
        int elapsed;
        int duration;
        int awaitMenu = 35;
        boolean opened;
        boolean closeWhenSeated;

        Lid(BlockPos barrel, Direction facing) {
            this.barrel = barrel.immutable();
            this.facing = facing;
            this.seat = barrel.getCenter().add(normal(facing).scale(0.5));
            this.seatedTurn = facing.getRotation();
            this.at = this.before = this.seat;
            this.turn = new Quaternionf(seatedTurn);
            this.beforeTurn = new Quaternionf(turn);
        }

        void grab(HandPose palm) {
            hand = palm.hand();
            Quaternionf inverse = new Quaternionf(palm.rotation()).invert();
            Vec3 offset = at.subtract(palm.position());
            grip = inverse.transform(new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
            gripTurn = inverse.mul(turn, new Quaternionf());
            velocity = Vec3.ZERO;
            motion = Motion.HELD;
        }

        void glide(Motion next, Vec3 point, Quaternionf rotation, int ticks) {
            motion = next;
            hand = null;
            start = at;
            startTurn = new Quaternionf(turn);
            end = point;
            endTurn = new Quaternionf(rotation);
            duration = ticks;
            elapsed = 0;
        }

        void returnToBarrel(boolean close) {
            closeWhenSeated |= close;
            if (motion != Motion.RETURNING && motion != Motion.SEATED) {
                glide(Motion.RETURNING, seat, seatedTurn, RETURN_TICKS);
            }
        }

        boolean canSeat() {
            Vector3f up = turn.transform(new Vector3f(0, 1, 0));
            return at.distanceToSqr(seat) < SNAP_DISTANCE * SNAP_DISTANCE
                    && up.dot(facing.getStepX(), facing.getStepY(), facing.getStepZ()) > 0.62F;
        }
    }

    private BarrelLids() {
    }

    static void pulled(BlockPos pos, Direction facing, HandPose palm, Vec3 travel) {
        Lid lid = new Lid(pos, facing);
        lid.at = lid.before = lid.seat.add(travel);
        lid.grab(palm);
        lids.put(lid.barrel, lid);
    }

    static void opened(StationView view) {
        var state = view.level().getBlockState(view.pos());
        Lid lid = lids.computeIfAbsent(view.pos(), pos -> new Lid(pos, state.getValue(BarrelBlock.FACING)));
        lid.opened = true;
        if (lid.motion == Motion.SEATED || lid.motion == Motion.RETURNING) {
            slideAside(view.level(), lid);
        }
    }

    static void closed(StationView view) {
        Lid lid = lids.get(view.pos());
        if (lid != null) {
            lid.opened = false;
            lid.returnToBarrel(false);
        }
    }

    static boolean returning(StationView view) {
        Lid lid = lids.get(view.pos());
        return lid != null && lid.motion == Motion.RETURNING;
    }

    static boolean owns(InteractionHand hand) {
        return lids.values().stream().anyMatch(lid -> lid.hand == hand);
    }

    static boolean inReach(HandPose palm) {
        return detachedAt(palm) != null;
    }

    static boolean grab(HandPose palm) {
        Lid lid = detachedAt(palm);
        if (lid == null) {
            return false;
        }
        lid.grab(palm);
        return true;
    }

    private static Lid detachedAt(HandPose palm) {
        Lid nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Lid lid : lids.values()) {
            if (!lid.opened || lid.hand != null || lid.motion == Motion.RETURNING || lid.motion == Motion.SEATED) {
                continue;
            }
            Vec3 delta = palm.position().subtract(lid.at);
            Vector3f local = new Quaternionf(lid.turn).invert().transform((float) delta.x, (float) delta.y, (float) delta.z,
                    new Vector3f());
            if (Math.abs(local.y) < 0.18 && local.x * local.x + local.z * local.z < (CAP_RADIUS + 0.10) * (CAP_RADIUS + 0.10)
                    && delta.lengthSqr() < best) {
                nearest = lid;
                best = delta.lengthSqr();
            }
        }
        return nearest;
    }

    static void tick(LocalPlayer player) {
        Level now = player == null ? null : player.level();
        if (level != now) {
            lids.clear();
            level = now;
        }
        if (player == null) {
            return;
        }
        for (Lid lid : new ArrayList<>(lids.values())) {
            var state = level.getBlockState(lid.barrel);
            if (!state.is(Blocks.BARREL) || state.getValue(BarrelBlock.FACING) != lid.facing) {
                lids.remove(lid.barrel);
                continue;
            }
            lid.before = lid.at;
            lid.beforeTurn.set(lid.turn);
            if (!lid.opened && --lid.awaitMenu <= 0) {
                lid.returnToBarrel(false);
            }
            if (lid.opened && lid.motion != Motion.RETURNING && player.getEyePosition().distanceToSqr(lid.barrel.getCenter()) > 3.35 * 3.35) {
                lid.returnToBarrel(true);
            }
            switch (lid.motion) {
                case HELD -> held(lid);
                case AIRBORNE -> fall(player, lid);
                case SLIDING, RETURNING -> glide(lid);
                case RESTING -> { }
                case SEATED -> {
                    if (!lid.opened) {
                        lids.remove(lid.barrel);
                    }
                }
            }
        }
    }

    private static void held(Lid lid) {
        InteractionHand side = lid.hand;
        HandPose palm = Hands.pose(side);
        if (palm == null) {
            lid.returnToBarrel(lid.opened);
            return;
        }
        if (!Hands.isClosed(side)) {
            lid.hand = null;
            if (lid.canSeat()) {
                lid.returnToBarrel(lid.opened);
            } else {
                Vec3 velocity = palm.velocity() == null ? Vec3.ZERO : palm.velocity();
                lid.velocity = velocity.lengthSqr() > 0.68 * 0.68 ? velocity.normalize().scale(0.68) : velocity;
                lid.motion = Motion.AIRBORNE;
            }
            return;
        }
        Vector3f offset = palm.rotation().transform(new Vector3f(lid.grip));
        lid.at = palm.position().add(offset.x, offset.y, offset.z);
        lid.turn.set(palm.rotation()).mul(lid.gripTurn);
        if (lid.canSeat()) {
            float pull = (float) Mth.clamp((SNAP_DISTANCE - lid.at.distanceTo(lid.seat)) * 2.8, 0.0, 0.58);
            lid.at = lid.at.lerp(lid.seat, pull);
            lid.turn.slerp(lid.seatedTurn, pull);
        }
    }

    private static void fall(LocalPlayer player, Lid lid) {
        lid.velocity = lid.velocity.add(0, -0.035, 0).scale(0.96);
        Vec3 next = lid.at.add(lid.velocity);
        Vec3 base = new Vec3(0, CAP_THICKNESS, 0);
        BlockHitResult hit = level.clip(new ClipContext(lid.at.subtract(base), next.subtract(base),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP && !hit.isInside()) {
            lid.glide(Motion.SLIDING, hit.getLocation().add(base), laidFlat(lid.turn), 5);
            return;
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 face = normal(hit.getDirection());
            lid.velocity = lid.velocity.subtract(face.scale(1.25 * lid.velocity.dot(face))).scale(0.7);
            next = hit.getLocation().add(base).add(face.scale(0.045));
        }
        lid.at = next;
        lid.turn.rotateLocalX((float) (0.08 + lid.velocity.length() * 0.35)).rotateLocalZ(0.05F);
        if (next.distanceToSqr(lid.seat) > 5.0 * 5.0 || hit.isInside()) {
            lid.returnToBarrel(lid.opened);
        }
    }

    private static void glide(Lid lid) {
        float share = Math.min(1.0F, ++lid.elapsed / (float) lid.duration);
        float eased = share * share * (3.0F - 2.0F * share);
        double height = lid.motion == Motion.RETURNING ? 0.13 : 0.18 * Math.min(1.0, lid.start.distanceTo(lid.end));
        lid.at = lid.start.lerp(lid.end, eased).add(0, Math.sin(Math.PI * eased) * height, 0);
        lid.turn.set(lid.startTurn).slerp(lid.endTurn, eased);
        if (share >= 1.0F) {
            boolean returning = lid.motion == Motion.RETURNING;
            lid.motion = returning ? Motion.SEATED : Motion.RESTING;
            if (returning && lid.closeWhenSeated) {
                lid.closeWhenSeated = false;
                StorageStations.closeByLid(lid.barrel);
            }
        }
    }

    private static void slideAside(Level level, Lid lid) {
        Direction side = lid.facing.getAxis().isHorizontal() ? lid.facing.getClockWise() : Direction.EAST;
        Vec3 tangent = normal(side);
        Vec3 outward = normal(lid.facing).scale(0.36);
        LocalPlayer player = Minecraft.getInstance().player;
        Vec3 target = lid.seat.add(tangent.scale(0.93)).add(outward);
        if (!level.getBlockState(BlockPos.containing(target)).getCollisionShape(level, BlockPos.containing(target)).isEmpty()) {
            target = lid.seat.subtract(tangent.scale(0.93)).add(outward);
        }
        Vec3 air = target.add(0, 0.19, 0);
        if (player != null) {
            var hit = level.clip(new ClipContext(air, target.add(0, -1.16, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP && !hit.isInside()) {
                target = hit.getLocation().add(0, CAP_THICKNESS, 0);
            }
        }
        lid.glide(Motion.SLIDING, target, laidFlat(lid.turn), 11);
    }

    private static Quaternionf laidFlat(Quaternionf turn) {
        Vector3f forward = turn.transform(new Vector3f(0, 0, 1));
        return new Quaternionf().rotationY((float) Math.atan2(forward.x, forward.z));
    }

    static void draw(StationView view) {
        var state = view.level().getBlockState(view.pos());
        if (!(view instanceof ClientStation station) || !state.is(Blocks.BARREL)) {
            return;
        }
        boolean hidden = view.isBlockHidden();
        view.node("interior").ifPresent(node -> node.setVisible(hidden));
        view.node("removable_lid").ifPresent(node -> {
            node.setVisible(hidden);
            if (!hidden) {
                return;
            }
            Lid lid = lids.get(view.pos());
            Direction side = state.getValue(BarrelBlock.FACING);
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            Vec3 position = lid == null ? view.pos().getCenter().add(normal(side).scale(0.5)) : lid.before.lerp(lid.at, partial);
            Quaternionf worldTurn = lid == null ? side.getRotation() : new Quaternionf(lid.beforeTurn).slerp(lid.turn, partial);
            Vec3 delta = position.subtract(Vec3.atLowerCornerOf(view.pos()));
            Matrix4f frame = station.stationToWorld(new Matrix4f());
            Quaternionf stationTurn = frame.getUnnormalizedRotation(new Quaternionf());
            Vector3f local = frame.invert().transformPosition((float) delta.x, (float) delta.y, (float) delta.z, new Vector3f());
            Vector3f angles = stationTurn.invert().mul(worldTurn).getEulerAnglesYXZ(new Vector3f()).mul(Mth.RAD_TO_DEG);
            node.moveTo(local.x, local.y, local.z, 0);
            node.rotateTo(angles.x, angles.y, angles.z, 0);
        });
    }

    private static Vec3 normal(Direction direction) {
        return Vec3.atLowerCornerOf(direction.getNormal());
    }
}
