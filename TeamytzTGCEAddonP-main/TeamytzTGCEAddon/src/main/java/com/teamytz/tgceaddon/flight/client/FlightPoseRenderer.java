package com.teamytz.tgceaddon.flight.client;

import com.teamytz.tgceaddon.flight.FlightConfig;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightState;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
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

        // 与 RenderLivingBase.applyRotations 相同的朝向旋转
        GlStateManager.rotate(180.0F - rotationYaw, 0.0F, 1.0F, 0.0F);

        // 原版 RenderPlayer 鞘翅分支：稳定后（ticksElytraFlying>=10）整体转 -90°-俯仰
        float f = 100.0F + partialTicks;
        float f1 = MathHelper.clamp(f * f / 100.0F, 0.0F, 1.0F);
        GlStateManager.rotate(f1 * (-90.0F - player.rotationPitch), 1.0F, 0.0F, 0.0F);

        // 让机身朝向与运动方向/视线对齐（原版同款）
        Vec3d look = player.getLook(partialTicks);
        double d0 = player.motionX * player.motionX + player.motionZ * player.motionZ;
        double d1 = look.x * look.x + look.z * look.z;
        if (d0 > 0.0D && d1 > 0.0D) {
            double d2 = (player.motionX * look.x + player.motionZ * look.z)
                    / (Math.sqrt(d0) * Math.sqrt(d1));
            double d3 = player.motionX * look.z - player.motionZ * look.x;
            GlStateManager.rotate((float) (Math.signum(d3) * Math.acos(MathHelper.clamp(d2, -1.0D, 1.0D)))
                    * 180.0F / 3.1415927F, 0.0F, 1.0F, 0.0F);
        }
        return true;
    }
}
