package com.pockyl.handson_vanilla.mixin;

import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The camel model's saddle, for the mount station's see-through saddle. */
@Mixin(CamelModel.class)
public interface CamelModelAccessor {
    @Accessor("saddleParts")
    ModelPart[] handson_vanilla$saddleParts();
}
