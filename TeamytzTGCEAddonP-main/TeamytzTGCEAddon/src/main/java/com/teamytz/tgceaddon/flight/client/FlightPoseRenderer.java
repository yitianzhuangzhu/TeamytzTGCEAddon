package com.teamytz.tgceaddon.flight.client;

import com.teamytz.tgceaddon.flight.FlightConfig;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightState;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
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

        // 1.08.0：第三人称模型朝向不再跟随鼠标视角（自由观察会把玩家一起转起来），
        // 而是与机体飞行方向（state.forward，按 tick 插值）一致。
        Vec3d prev = s.prevForward != null ? s.prevForward : s.forward;
        Vec3d dir = prev.scale(1.0D - partialTicks).add(s.forward.scale(partialTicks));
        if (dir.lengthVector() < 1.0E-4D) {
            dir = s.forward;
        }
        dir = dir.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) Math.toDegrees(-Math.asin(FlightMath.clamp(dir.y, -1.0D, 1.0D)));
        // 1.08.1：把机体滚转（bank，右滚为正）绕飞行前向轴应用到第三人称模型。
        // 先叠加绕世界前向轴的 roll，再套原有 yaw/pitch 俯卧姿态，模型做横滚/盘旋时不再看着像平飞。
        double bank = s.prevBankDeg + (s.bankDeg - s.prevBankDeg) * partialTicks;
        GlStateManager.rotate((float) bank, (float) dir.x, (float) dir.y, (float) dir.z);
        GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-90.0F - pitch, 1.0F, 0.0F, 0.0F);
        return true;
    }
}
