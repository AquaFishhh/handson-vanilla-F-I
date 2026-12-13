package com.pockyl.handson_vanilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandProps;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class HeldWrittenBook {
    private static final float SCALE = 0.057F;
    private static final float OPEN = 1.5F;
    private static final float SHEET = 1.38F;
    private static final WrittenPages PAGES = new WrittenPages();
    private static final OpenBook BOOK = new OpenBook(WrittenPages.WIDTH, WrittenPages.HEIGHT, PAGES::paint);
    private static BookHandTurn turn = new BookHandTurn();
    private static InteractionHand lastHolder;
    private static long lastFrame;
    private static MultiBufferSource.BufferSource buffers;

    private HeldWrittenBook() {
    }

    private static boolean book(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) || stack.is(Items.WRITABLE_BOOK);
    }

    private static InteractionHand holder() {
        var player = Minecraft.getInstance().player;
        if (player == null || !VanillaConfig.lectern() || !Hands.isActive()) {
            return null;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            if (book(HandProps.equippedStack(player, hand)) && Hands.pose(hand) != null) {
                return hand;
            }
        }
        return null;
    }

    public static boolean replaces(ItemStack stack, InteractionHand side) {
        return book(stack) && holder() == side;
    }

    public static boolean wantsGrip(InteractionHand hand) {
        InteractionHand side = holder();
        if (side == null || side == hand || !HandProps.equippedStack(Minecraft.getInstance().player, hand).isEmpty()
                || !HandProps.heldStack(hand).isEmpty()) {
            return false;
        }
        HandPose palm = Hands.pose(side);
        HandPose other = Hands.pose(hand);
        return palm != null && other != null && (BOOK.isHandTurning() || palm.position().distanceToSqr(other.position()) < 0.85);
    }

    public static void render(PoseStack pose, Vec3 camera) {
        InteractionHand side = holder();
        if (side == null) {
            if (lastHolder != null) {
                BOOK.cancelHandTurn();
                turn = new BookHandTurn();
                lastHolder = null;
            }
            return;
        }
        var player = Minecraft.getInstance().player;
        HandPose palm = Hands.pose(side);
        if (palm == null) {
            return;
        }
        if (PAGES.read(HandProps.equippedStack(player, side))) {
            BOOK.jumpTo(0);
        }
        if (lastHolder != side) {
            BOOK.cancelHandTurn();
            turn = new BookHandTurn();
            lastHolder = side;
        }
        Quaternionf rotation = new Quaternionf(palm.rotation()).rotateY(-(float) Math.PI / 2.0F);
        Vector3f grip = rotation.transform(new Vector3f(0.0F, -3.4F, 0.0F).mul(SCALE));
        Vec3 centre = palm.position().subtract(grip.x, grip.y, grip.z);
        InteractionHand other = side == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        HandPose free = HandProps.equippedStack(player, other).isEmpty() && HandProps.heldStack(other).isEmpty() ? Hands.pose(other) : null;
        Vector3f finger = null;
        if (free != null) {
            Vec3 from = free.position().subtract(centre);
            finger = rotation.transformInverse(new Vector3f((float) from.x, (float) from.y, (float) from.z)).div(SCALE);
        }
        long now = Util.getMillis();
        BOOK.frame(Math.min(0.05F, (now - lastFrame) / 1000.0F));
        lastFrame = now;
        int target = turn.update(BOOK, other, finger, free != null && Hands.isClosed(other), PAGES.spreads(), WrittenPages.WIDTH, OPEN, SHEET);
        if (target >= 0) {
            player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.65F, 1.0F);
        }
        if (buffers == null) {
            buffers = MultiBufferSource.immediate(new ByteBufferBuilder(16384));
        }
        pose.pushPose();
        pose.translate(centre.x - camera.x, centre.y - camera.y, centre.z - camera.z);
        pose.mulPose(rotation);
        pose.scale(SCALE, SCALE, SCALE);
        BOOK.draw(pose, buffers, LightTexture.FULL_BRIGHT, OPEN, SHEET, -SHEET, 1.0F, 1.0F);
        pose.popPose();
        buffers.endBatch();
    }
}
