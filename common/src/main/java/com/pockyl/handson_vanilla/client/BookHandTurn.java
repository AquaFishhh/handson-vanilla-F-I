package com.pockyl.handson_vanilla.client;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A page gripped at its outside edge; movement is measured about the book's spine in its own space. */
final class BookHandTurn {
    private static final float EDGE_DEPTH = 2.5F;
    private static final float EDGE_SHARE = 0.3F;
    private final boolean[] closed = new boolean[InteractionHand.values().length];
    private InteractionHand holding;
    private int direction;
    private float grabbedAt;

    int update(OpenBook book, InteractionHand side, Vector3f palm, boolean pressed, int spreads, int width, float open, float sheet) {
        int i = side.ordinal();
        boolean justPressed = pressed && !closed[i];
        closed[i] = pressed;
        if (holding == side) {
            if (!book.isHandTurning()) {
                holding = null;
                return -1;
            }
            if (palm != null) {
                float angle = angle(palm, open);
                book.dragHandTurn((grabbedAt - angle) / Math.max(0.25F, 2.0F * sheet));
            }
            if (!pressed || palm == null) {
                holding = null;
                return book.finishHandTurn(palm != null);
            }
            return -1;
        }
        if (holding != null || palm == null || !justPressed || open <= 0.25F) {
            return -1;
        }
        OpenBook.Touch touch = book.touch(palm, new Matrix4f(), open, sheet, -sheet).orElse(null);
        if (touch == null || Math.abs(touch.before()) * WorldBooks.SCALE > EDGE_DEPTH) {
            return -1;
        }
        OpenBook.Hit hit = touch.hit();
        int way = hit.right() ? 1 : -1;
        int target = book.spread() + way;
        boolean edge = hit.right() ? hit.x() >= width * (1.0F - EDGE_SHARE) : hit.x() < width * EDGE_SHARE;
        if (edge && target >= 0 && target < spreads && book.startHandTurn(target)) {
            holding = side;
            direction = way;
            grabbedAt = angle(palm, open);
        }
        return -1;
    }

    private float angle(Vector3f palm, float open) {
        return (float) Math.atan2(-direction * palm.z, Math.max(0.0F, palm.x - OpenBook.spineFoot(open).x));
    }
}
