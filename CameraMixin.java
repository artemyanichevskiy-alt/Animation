package com.animstudio.mixin;

import com.animstudio.Studio;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow private boolean thirdPerson;

    @Inject(method = "update", at = @At("TAIL"))
    private void animstudio$update(BlockView area, Entity focused, boolean tp, boolean inverted, float tickDelta, CallbackInfo ci) {
        if (Studio.active) {
            this.thirdPerson = true;
            this.setRotation(Studio.cyaw, Studio.cpitch);
            this.setPos(Studio.cx, Studio.cy, Studio.cz);
        }
    }
}
