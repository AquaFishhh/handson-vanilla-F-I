package com.pockyl.handson_vanilla.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The armour an animal wears on its body: set for a moment on this client while another mod's armour layer draws the armour
 * carried to it at the mount station, without the game's equip sound, event or drop chance.
 */
@Mixin(Mob.class)
public interface MobBodyArmorAccessor {
    @Accessor("bodyArmorItem")
    ItemStack handson_vanilla$bodyArmor();

    @Accessor("bodyArmorItem")
    void handson_vanilla$setBodyArmor(ItemStack stack);
}
