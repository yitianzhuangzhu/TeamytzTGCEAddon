package com.teamytz.tgceaddon.entities.partner;

import net.minecraft.entity.EntityLiving;

/**
 * 自定义移动助手（v2，0.62.1）。
 *
 * <h3>为什么需要它</h3>
 * <p>1.12.2 的 {@code EntityMoveHelper.onUpdateMoveHelper()} 在手里有路径时会做：</p>
 * <pre>
 *   float f = atan2(dz, dx) * 180/π - 90;
 *   this.entity.rotationYaw = limitAngle(this.entity.rotationYaw, f, 90.0F);   // ← 最多 90°/tick
 * </pre>
 * <p>它会**每 tick 把 rotationYaw 拉向寻路方向**（一次最多 90°）。而我们的
 * {@link PartnerLowerBody} 是以 1°/tick 平滑转向的 —— 两者互相拉扯，
 * 表现为"转向时被突然抽走/转回去"。</p>
 *
 * <p>这里用"保存-恢复"的方式屏蔽它的 yaw 改写：先记住我们的朝向，跑完原逻辑（它负责位移），
 * 再把朝向写回我们的值。这样：</p>
 * <ul>
 *   <li>移动：仍由原版 MoveHelper 处理（寻路/上台阶/避障都正常）</li>
 *   <li>朝向：**只有** {@link PartnerLowerBody} 能决定</li>
 * </ul>
 */
public class PartnerMoveHelper extends net.minecraft.entity.ai.EntityMoveHelper {

    private final EntityDreadnoughtPartner partner;

    public PartnerMoveHelper(EntityDreadnoughtPartner partner) {
        super(partner);
        this.partner = partner;
    }

    @Override
    public void onUpdateMoveHelper() {
        float savedYaw = this.partner.rotationYaw;
        super.onUpdateMoveHelper();
        // 原版可能把 rotationYaw 拉向移动方向，这里恢复，交给 PartnerLowerBody 统一控制
        this.partner.rotationYaw = savedYaw;
    }
}
