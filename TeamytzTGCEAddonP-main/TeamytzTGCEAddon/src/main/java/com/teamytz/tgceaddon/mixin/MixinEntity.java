package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import com.teamytz.tgceaddon.util.TemperatureSystem;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 接管实体渲染的光照输入（1.02.3，带完整调试）。
 *
 * <p>实体亮度走 {@code Entity.getBrightnessForRender()}（srg {@code func_70070_b}），
 * 覆盖它 → 实体亮度由温度决定。</p>
 */
@Mixin(Entity.class)
public class MixinEntity {

    private static int dbgCount = 0;

    @Inject(
            method = "func_70070_b()I",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$temperatureBrightness(CallbackInfoReturnable<Integer> cir) {
        boolean apply = ThermalRenderScope.shouldApplyTemperatureLight();
        ThermalRenderScope.noteCall(apply);
        if (!apply) {
            return;
        }

        Entity self = (Entity) (Object) this;
        World world = self.world;
        if (world == null) {
            return;
        }

        double temp = TemperatureSystem.entity(self);
        int bright = ThermalLightCache.brightnessForEntity(world, self.posX, self.posY, self.posZ, temp);
        if (bright < 0) {
            return;
        }

        int packed = (bright << 20) | (bright << 4);
        cir.setReturnValue(packed);

        dbgCount++;
        if (dbgCount <= 10) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinEntity {} 温度={}°C 档={} packed=0x{}",
                    self.getName(), String.format("%.1f", temp), bright, Integer.toHexString(packed));
        }
    }
}
