package com.pockyl.handson_vanilla.mixin;

import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandsSession;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.handson_vanilla.client.RecipeBook;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(value = HandsSession.class, remap = false)
abstract class RecipeBookGripMixin {
    @Shadow
    private static NodeInstance panelAt(HandPose pose) {
        throw new AssertionError();
    }

    private static NodeInstance handson_vanilla$pagePanel(HandPose palm) {
        ClientStation station = HandsSession.station();
        if (station != null && palm != null && station.node("book_open").orElse(null) instanceof NodeInstance node
                && node.painter() instanceof RecipeBook book && book.reachesPage(station, node, palm.hand())) {
            return node;
        }
        return null;
    }

    @Inject(method = "reaches", at = @At("HEAD"), cancellable = true, require = 1)
    private static void handson_vanilla$pageInReach(InteractionHand hand, CallbackInfoReturnable<Boolean> result) {
        if (handson_vanilla$pagePanel(Hands.pose(hand)) != null) {
            result.setReturnValue(true);
        }
    }

    @WrapOperation(method = "grips", at = @At(value = "INVOKE", target = "Lcom/pockyl/diegesis/impl/client/hands/HandsSession;"
            + "panelAt(Lcom/pockyl/diegesis/impl/client/hands/HandPose;)Lcom/pockyl/diegesis/impl/client/scene/NodeInstance;"), require = 1)
    private static NodeInstance handson_vanilla$findRaisedPage(HandPose palm, Operation<NodeInstance> original) {
        NodeInstance page = handson_vanilla$pagePanel(palm);
        return page != null ? page : original.call(palm);
    }

    @WrapOperation(method = "grips", at = @At(value = "INVOKE", target = "Lcom/pockyl/diegesis/impl/client/hands/HandsSession;"
            + "held(Lnet/minecraft/world/InteractionHand;)Lcom/pockyl/diegesis/impl/client/scene/NodeInstance;"))
    private static NodeInstance handson_vanilla$keepBookStillForPage(InteractionHand otherHand, Operation<NodeInstance> original) {
        InteractionHand side = otherHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        HandPose palm = Hands.pose(side);
        ClientStation station = HandsSession.station();
        NodeInstance panel = handson_vanilla$pagePanel(palm);
        if (panel == null && palm != null) {
            panel = panelAt(palm);
        }
        if (station != null && panel != null && panel.painter() instanceof RecipeBook book && book.grabPage(station, panel, side)) {
            // The normal grip path consumes this grip but leaves the book where it is, including when the other hand holds it.
            return panel;
        }
        return original.call(otherHand);
    }
}
