package com.teamytz.tgceaddon.flight.client;

import com.teamytz.tgceaddon.flight.FlightConfig;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightState;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.05.0：CUSTOM 飞行时的玩家渲染姿态（客户端）。
 *
 * <p>复刻原版 RenderPlayer.applyRotations 的鞘翅分支：
 * 玩家不再站立，而是横向（俯卧）沿视线/速度方向飞行。仅影响渲染，不改变命中箱与逻辑。</p>
 */
@SideOnly(Side.CLIENT)
public final class FlightPoseRenderer {

    private FlightPoseRenderer() {
    }

    /**
     * 在 RenderPlayer.applyRotations 的 HEAD 调用；返回 true 表示已应用并应取消原版旋转。
     */
    public static boolean applyCustomPose(AbstractClientPlayer player, float rotationYaw,
                                          float rotationPitch, float partialTicks) {
        if (!FlightConfig.customFlightEnabled || player == null || player.world == null
                || !player.world.isRemote) {
            return false;
        }
        FlightState s = FlightManager.getClientState(player);
        if (s == null || !s.phase.isCustomFlight()) {
            return false;
        }

        // 1.05.1 修复"原地转圈"：不再跟随原版 RenderPlayer 的 motion/look 夹角额外 Y 旋转
        //（飞行中 renderYawOffset 与速度/视线容易周期错位，导致模型绕中心自转）。
        // 直接使用视角 yaw/pitch（鼠标指向=飞行方向）做插值，模型稳定朝飞行方向横向俯卧。
        float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * partialTicks;
        float pitch = player.prevRotationPitch + (player.rotationPitch - player.prevRotationPitch) * partialTicks;
        GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-90.0F - pitch, 1.0F, 0.0F, 0.0F);
        return true;
    }
}
