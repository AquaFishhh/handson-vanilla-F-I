package com.pockyl.handson_vanilla.mixin;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The animal's flags (saddled is 4): set for a moment on this client while a preview of another mod's saddle is drawn. */
@Mixin(AbstractHorse.class)
public interface AbstractHorseInvoker {
    @Invoker("setFlag")
    void handson_vanilla$setFlag(int flag, boolean set);

    @Invoker("getFlag")
    boolean handson_vanilla$getFlag(int flag);
}
