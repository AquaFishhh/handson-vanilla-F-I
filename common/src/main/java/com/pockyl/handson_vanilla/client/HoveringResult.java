package com.pockyl.handson_vanilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.NodeView;

import com.pockyl.handson_vanilla.HandsOnVanilla;

/**
 * What a strike makes, hovering over the work, bobbing and swaying to the camera; it grows in when it first appears, so the
 * thing to click announces itself, and under the cursor it lights up, swells a little and shows its tooltip. And the piece just
 * struck, rising off the work for a moment where it was made. Where the result's wear matters (the anvil, the grindstone, the smithing table) its durability bar
 * hangs under it, vanilla's bar turned to the camera, so the player reads how far the repair takes it before striking.
 */
final class HoveringResult {
    private static final float BOB = 0.5F;
    private static final float BOB_RATE = 2.2F;
    private static final float SWAY = 18.0F;
    private static final float SWAY_RATE = 1.3F;
    /** Seconds the result takes to grow in, and how much larger it is under the cursor. */
    private static final float GROW = 0.12F;
    private static final float HOVER_SWELL = 0.1F;
    /** The struck piece: seconds it shows, how high it rises (pixels), how much larger it starts. */
    static final float FORGED = 0.3F;
    private static final float FORGED_RISE = 3.0F;
    private static final float FORGED_SWELL = 0.15F;
    /** Vanilla's durability bar in an item's pixels (16 to its width): the track's width, its gap under the item, its height. */
    private static final float BAR_WIDTH = 13.0F;
    private static final float BAR_GAP = 1.0F;
    private static final float BAR_HEIGHT = 2.0F;
    private static final ResourceLocation WHITE = HandsOnVanilla.id("block/white");

    private final float size;
    private final boolean durability;
    private ItemStack seen = ItemStack.EMPTY;
    private float appearedAt;
    private float hover;

    HoveringResult(float size) {
        this(size, false);
    }

    /** {@code durability}: a worn result shows its durability bar under it. */
    HoveringResult(float size, boolean durability) {
        this.size = size;
        this.durability = durability;
    }

    /**
     * Every frame: the node's tooltip is the result's, so the player reads what a strike gives before striking; the swell follows
     * the cursor. {@code shown}: whether the result is drawn now (not while it is being struck).
     */
    void frame(NodeView node, ItemStack made, boolean shown, float dt) {
        node.setTooltipItem(shown ? made : ItemStack.EMPTY);
        float wanted = shown && !made.isEmpty() && node.isHovered() ? 1.0F : 0.0F;
        hover = Mth.lerp(Math.min(1.0F, dt * 14.0F), hover, wanted);
    }

    /** Draws the hovering result at the node, {@code clock} being the station's seconds. */
    void paint(Level level, ItemStack made, float clock, PoseStack poseStack, MultiBufferSource buffers, int light) {
        if (!ItemStack.matches(made, seen)) {
            if (seen.isEmpty() || made.isEmpty() || !ItemStack.isSameItem(made, seen)) {
                appearedAt = clock;
            }
            seen = made.copy();
        }
        if (made.isEmpty()) {
            return;
        }
        float scale = size * outCubic((clock - appearedAt) / GROW) * (1.0F + HOVER_SWELL * hover);
        boolean block = Minecraft.getInstance().getItemRenderer().getModel(made, level, null, 0).isGui3d();
        float bob = BOB * (1.0F + (float) Math.sin(clock * BOB_RATE));
        poseStack.pushPose();
        poseStack.translate(0.0F, scale * (block ? 0.25F : 0.5F) + bob, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F + SWAY * (float) Math.sin(clock * SWAY_RATE)));
        poseStack.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(made, ItemDisplayContext.FIXED, hover > 0.5F ? LightTexture.FULL_BRIGHT : light,
                OverlayTexture.NO_OVERLAY, poseStack, DiegesisClient.items(buffers), level, 0);
        poseStack.popPose();
        if (durability && made.isBarVisible()) {
            poseStack.pushPose();
            poseStack.translate(0.0F, bob, 0.0F);
            paintBar(made, scale / 16.0F, poseStack, buffers);
            poseStack.popPose();
        }
    }

    /**
     * Vanilla's durability bar as a slot draws it (a black track, the fill on its top row, the item's own width and colour), hung
     * under the item's foot and turned to the camera like the name tags: drawn in the camera's axes where the pose stands.
     * {@code pixel}: one of the item's pixels in the pose's units.
     */
    private static void paintBar(ItemStack made, float pixel, PoseStack poseStack, MultiBufferSource buffers) {
        Matrix4f pose = poseStack.last().pose();
        Vector3f at = pose.getTranslation(new Vector3f());
        float unit = new Vector3f(pose.m00(), pose.m01(), pose.m02()).length() * pixel;
        Matrix4f matrix = new Matrix4f().translation(at).rotate(Minecraft.getInstance().gameRenderer.getMainCamera().rotation())
                .scale(unit, -unit, unit);
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(WHITE);
        VertexConsumer consumer = buffers.getBuffer(RenderType.text(TextureAtlas.LOCATION_BLOCKS));
        float left = -BAR_WIDTH / 2.0F;
        rect(consumer, matrix, white, left, BAR_GAP, left + BAR_WIDTH, BAR_GAP + BAR_HEIGHT, 0.0F, 0xFF000000);
        rect(consumer, matrix, white, left, BAR_GAP, left + made.getBarWidth(), BAR_GAP + 1.0F, 0.05F, 0xFF000000 | made.getBarColor());
    }

    /** A flat colour from (x0, y0) to (x1, y1), y down, {@code lift} towards the camera, wound as the font's glyphs. */
    private static void rect(VertexConsumer consumer, Matrix4f matrix, TextureAtlasSprite white, float x0, float y0, float x1, float y1,
            float lift, int argb) {
        int a = argb >>> 24;
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        int light = LightTexture.FULL_BRIGHT;
        consumer.addVertex(matrix, x0, y0, lift).setColor(r, g, b, a).setUv(white.getU0(), white.getV0()).setLight(light);
        consumer.addVertex(matrix, x0, y1, lift).setColor(r, g, b, a).setUv(white.getU0(), white.getV1()).setLight(light);
        consumer.addVertex(matrix, x1, y1, lift).setColor(r, g, b, a).setUv(white.getU1(), white.getV1()).setLight(light);
        consumer.addVertex(matrix, x1, y0, lift).setColor(r, g, b, a).setUv(white.getU1(), white.getV0()).setLight(light);
    }

    /** The piece just struck, {@code age} seconds after the blow: it rises off the work and settles from a little larger. */
    static void paintForged(Level level, ItemStack forged, float age, float itemSize, PoseStack poseStack, MultiBufferSource buffers,
            int light) {
        if (forged.isEmpty() || age < 0.0F || age >= FORGED) {
            return;
        }
        float t = outCubic(age / FORGED);
        float scale = itemSize * (1.0F + FORGED_SWELL * (1.0F - t));
        boolean block = Minecraft.getInstance().getItemRenderer().getModel(forged, level, null, 0).isGui3d();
        poseStack.pushPose();
        poseStack.translate(0.0F, FORGED_RISE * t + scale * (block ? 0.25F : 0.5F), 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(forged, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poseStack,
                DiegesisClient.items(buffers), level, 0);
        poseStack.popPose();
    }

    /** A piece lying flat where it was put, face up and its top away from the camera, as the scene lays a flat item in a slot. */
    static void paintLying(Level level, ItemStack stack, float itemSize, PoseStack poseStack, MultiBufferSource buffers, int light) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.07F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.scale(itemSize, itemSize, itemSize);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poseStack,
                DiegesisClient.items(buffers), level, 0);
        poseStack.popPose();
    }

    static float outCubic(float t) {
        float c = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - c * c * c;
    }
}
