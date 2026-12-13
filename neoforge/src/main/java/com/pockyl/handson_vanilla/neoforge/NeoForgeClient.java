package com.pockyl.handson_vanilla.neoforge;

import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import com.pockyl.handson_vanilla.client.HeldWrittenBook;

import com.pockyl.handson_vanilla.client.EmiSidebar;
import com.pockyl.handson_vanilla.client.HandsOnVanillaClient;
import com.pockyl.handson_vanilla.client.ViewerSlide;

/** Client setup on NeoForge. */
final class NeoForgeClient {
    /** Whether this frame's drawing after the screen was moved for the viewers' slide, to be put back. */
    private static boolean slid;

    private NeoForgeClient() {
    }

    static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                HeldWrittenBook.render(event.getPoseStack(), event.getCamera().getPosition());
            }
        });
        // A recipe viewer draws its list after the screen: moved right by what is left of the slide (ViewerSlide).
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.Render.Post event) -> {
            float offset = ViewerSlide.offset(event.getScreen());
            if (offset > 0.5F) {
                event.getGuiGraphics().pose().pushPose();
                event.getGuiGraphics().pose().translate(offset, 0.0F, 0.0F);
                slid = true;
            }
        });
        // EMI's sidebars at a station, between the two: EMI draws them over container screens only (EmiSidebar).
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, (ScreenEvent.Render.Post event) -> EmiSidebar.render(
                event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post event) -> {
            if (slid) {
                slid = false;
                event.getGuiGraphics().pose().popPose();
            }
        });
        HandsOnVanillaClient.init(FMLPaths.CONFIGDIR.get());
        LegendaryInventoryStacks.register();
        ConfigButton.register();
        // After the config: the furnace's models come only while its station is on.
        modBus.addListener(FurnacePack::add);
        // NeoForge's own GUI transform: a model with separate transforms gives its GUI model here (Shadow Drop's icons, GH #1 of
        // Hands-On Delight).
        HandsOnVanillaClient.setGuiModel((model, poseStack) -> model.applyTransform(ItemDisplayContext.GUI, poseStack, false));
    }
}
