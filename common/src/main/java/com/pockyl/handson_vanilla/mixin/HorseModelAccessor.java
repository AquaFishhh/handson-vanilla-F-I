package com.pockyl.handson_vanilla.mixin;

import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The horse model's saddle and the parts it hangs from, for the mount station's see-through saddle. */
@Mixin(HorseModel.class)
public interface HorseModelAccessor {
    @Accessor("saddleParts")
    ModelPart[] handson_vanilla$saddleParts();

    @Accessor("body")
    ModelPart handson_vanilla$body();

    @Accessor("headParts")
    ModelPart handson_vanilla$headParts();
}
