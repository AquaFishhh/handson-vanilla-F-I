package com.pockyl.handson_vanilla.mixin;

import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.hands.HandsSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = HandsSession.class, remap = false)
public interface StorageSessionInvoker {
    @Invoker("leaveOne")
    static void handson_vanilla$leaveOne(ClientStation station, boolean tellServer) {
        throw new AssertionError();
    }
}
