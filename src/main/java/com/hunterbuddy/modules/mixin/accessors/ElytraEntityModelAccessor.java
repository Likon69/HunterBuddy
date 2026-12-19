package com.hunterbuddy.modules.mixin.accessors;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ElytraModel.class)
public interface ElytraEntityModelAccessor {
   @Accessor("leftWing")
   ModelPart getLeftWing();

   @Accessor("rightWing")
   ModelPart getRightWing();
}
