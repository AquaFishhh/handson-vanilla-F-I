package com.pockyl.handson_vanilla.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRecipePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_vanilla.client.RecipeBookSent;

/**
 * Whether the server sent the player's recipe book after joining: a server that keeps it back (Recipe Essentials'
 * {@code recipebookShowAll}) means every recipe to be shown. At the tail both packets are on the render thread already.
 */
@Mixin(ClientPacketListener.class)
abstract class RecipeBookSentMixin {
    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void handson_vanilla$joined(ClientboundLoginPacket packet, CallbackInfo ci) {
        RecipeBookSent.joined();
    }

    @Inject(method = "handleAddOrRemoveRecipes", at = @At("TAIL"))
    private void handson_vanilla$recipes(ClientboundRecipePacket packet, CallbackInfo ci) {
        if (packet.getState() == ClientboundRecipePacket.State.INIT) {
            RecipeBookSent.arrived();
        }
    }
}
