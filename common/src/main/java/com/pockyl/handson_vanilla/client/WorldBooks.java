package com.pockyl.handson_vanilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import com.pockyl.diegesis.api.client.StationView;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The mod's book ({@link EnchantingBookModel}, through {@link OpenBook}) where vanilla draws its own: hovering over every enchanting
 * table and lying on every lectern with a book, in vanilla's place, pose and animation, so the book in the world is the one read at
 * the station: one book, wherever it is seen. Its loose sheets stand where vanilla's flipping pages are: the table's are covered in
 * runes ({@link RunePages}, the pages the station opens on), and the lectern shows the written book it holds.
 */
public final class WorldBooks {
    /**
     * The book's size against vanilla's, over the table and on the lectern, about its spine: at vanilla's size, a pixel wider, it
     * looks too big for its block. The stations read it at this size too.
     */
    public static final float SCALE = 0.8F;

    private static final Map<LecternBlockEntity, LecternText> LECTERNS = new WeakHashMap<>();

    private static final class LecternText {
        final WrittenPages pages = new WrittenPages();
        final OpenBook book = new OpenBook(WrittenPages.WIDTH, WrittenPages.HEIGHT, pages::paint);
        boolean fromMenu;
    }

    static void remember(StationView view, ItemStack stack, int page) {
        if (view != null && !stack.isEmpty() && view.level().getBlockEntity(view.pos()) instanceof LecternBlockEntity lectern) {
            LecternText text = LECTERNS.computeIfAbsent(lectern, ignored -> new LecternText());
            text.pages.read(stack);
            text.book.jumpTo(page / 2);
            text.fromMenu = true;
        }
    }

    public static void forget(LecternBlockEntity lectern) {
        LECTERNS.remove(lectern);
    }
    private static final OpenBook TABLE_BOOK = new OpenBook(RunePages.UNITS_WIDE, RunePages.UNITS_HIGH, (canvas, page, resting) -> {
    });
    /** How strong the table book's runes are near, and from how far (blocks) they fade out to none: far off they only flicker. */
    static final float RUNES_ALPHA = 0.7F;
    private static final double RUNES_NEAR = 10.0;
    private static final double RUNES_FAR = 16.0;
    private static float runes;

    static {
        TABLE_BOOK.setFiller((canvas, page) -> RunePages.paint(canvas, page, runes, RunePages.now()));
        TABLE_BOOK.setPaper(RunePages::paper);
    }

    private WorldBooks() {
    }

    /** As {@code EnchantTableRenderer} draws its book, in block units. */
    public static void drawEnchanting(EnchantingTableBlockEntity entity, float partial, PoseStack poseStack, MultiBufferSource buffers,
            int light) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.75F, 0.5F);
        float time = entity.time + partial;
        poseStack.translate(0.0F, 0.1F + Mth.sin(time * 0.1F) * 0.01F, 0.0F);
        float turn = entity.rot - entity.oRot;
        while (turn >= Mth.PI) {
            turn -= Mth.TWO_PI;
        }
        while (turn < -Mth.PI) {
            turn += Mth.TWO_PI;
        }
        poseStack.mulPose(Axis.YP.rotation(-(entity.oRot + turn * partial)));
        poseStack.mulPose(Axis.ZP.rotationDegrees(80.0F));
        float flip = Mth.lerp(partial, entity.oFlip, entity.flip);
        float open = (Mth.sin(time * 0.02F) * 0.1F + 1.25F) * Mth.lerp(partial, entity.oOpen, entity.open);
        double far = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .distanceTo(Vec3.atCenterOf(entity.getBlockPos()));
        runes = RUNES_ALPHA * (float) Mth.clamp((RUNES_FAR - far) / (RUNES_FAR - RUNES_NEAR), 0.0, 1.0);
        // Every page vanilla's flip turns is a page turned: the book shows the spread it has come to, going on or back.
        TABLE_BOOK.jumpTo(OpenBook.flipTurns(flip));
        float[] sheets = OpenBook.flipAngles(flip, open);
        draw(TABLE_BOOK, poseStack, buffers, light, open, sheets[0], sheets[1]);
        poseStack.popPose();
    }

    /** As {@code LecternRenderer} draws the book of a lectern that has one, in block units. */
    public static void drawLectern(LecternBlockEntity lectern, PoseStack poseStack, MultiBufferSource buffers, int light) {
        var state = lectern.getBlockState();
        LecternText text = LECTERNS.computeIfAbsent(lectern, ignored -> new LecternText());
        if (!lectern.getBook().isEmpty()) {
            text.pages.read(lectern.getBook());
            text.book.jumpTo(lectern.getPage() / 2);
        } else if (!text.fromMenu) {
            text.pages.read(ItemStack.EMPTY);
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 1.0625F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.getValue(LecternBlock.FACING).getClockWise().toYRot()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(67.5F));
        poseStack.translate(0.0F, -0.125F, 0.0F);
        // Vanilla's lectern pose: setupAnim(0, 0.1, 0.9, 1.2).
        float open = 1.25F * 1.2F;
        poseStack.scale(SCALE / 16.0F, SCALE / 16.0F, SCALE / 16.0F);
        text.book.draw(poseStack, buffers, light, open, 1.38F, -1.38F, 1.0F, 1.0F);
        poseStack.popPose();
    }

    private static void draw(OpenBook book, PoseStack poseStack, MultiBufferSource buffers, int light, float open, float right,
            float left) {
        // The book is laid out in pixels; a block entity renderer works in blocks.
        poseStack.scale(SCALE / 16.0F, SCALE / 16.0F, SCALE / 16.0F);
        book.draw(poseStack, buffers, light, open, right, left, 0.0F, 1.0F);
    }
}
