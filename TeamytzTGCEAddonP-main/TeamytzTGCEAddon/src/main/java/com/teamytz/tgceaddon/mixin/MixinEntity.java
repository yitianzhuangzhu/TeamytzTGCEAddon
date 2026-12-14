package com.teamytz.tgceaddon.mixin;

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
 * 接管实体渲染的光照输入（1.02.0）。
 *
 * <h3>原理</h3>
 * <p>实体的亮度不走 {@code World.getCombinedLight}，而是走
 * {@code Entity.getBrightnessForRender()}（返回自己的 lightmap 坐标）。
 * 覆写它 → 实体亮度也由温度决定。</p>
 *
 * <h3>为什么实体不进缓存</h3>
 * <p>实体数量少（几十个），而且位置每帧都在变，做坐标缓存没有收益。
 * 直接按 {@link TemperatureSystem#entity(Entity)} 算就好。</p>
 *
 * <h3>srg 名</h3>
 * <pre>
 *   Entity.getBrightnessForRender()  →  func_70070_b
 * </pre>
 * <p>注意有两个重载：{@code func_189214_a(F)I} 是带 partialTicks 的版本（部分子类覆写），
 * 这里注入的是无参版本 {@code func_70070_b()I} —— 那才是渲染器实际取用的那个。</p>
 */
@Mixin(Entity.class)
public class MixinEntity {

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

        // 玩家自己也要按自身温度显示（除非站在岩浆里，否则体温是恒定的）
        double temp = TemperatureSystem.entity(self);
        int bright = ThermalLightCache.brightnessForEntity(world, self.posX, self.posY, self.posZ, temp);
        if (bright < 0) {
            return;
        }

        cir.setReturnValue((bright << 20) | (bright << 4));
    }
}
