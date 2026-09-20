package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 基础炮塔（资产目录 models/Turret/turret，贴图 turret.png，256x256）。
 *
 * **武器按用户要求暂不实现**：本塔只完成模型 / 贴图 / 卡片接入，
 * 生成后朝向结构方向静静立在基座上，不索敌、不开火。
 *
 * 恢复/实现时要做的事：
 * 1. 把 {@link #getAttackRange()} 改成真实射程，并删掉 {@link #initEntityAI()} 的空覆写
 *    （基类会注册索敌 + 开火 AI）
 * 2. 实现 {@link #tryFire}（选弹药、定炮口；炮口像素坐标按 TURRET_GUIDE.md 的方法从 bbmodel 求）
 * 3. 若需要俯仰，先确定模型里的俯仰分组，再在模型类里加 renderTurret(...)
 */
public class EntityTurret extends EntityBaseTurret {

    /** 炮塔类型标识（对应卡片 NBT turretType） */
    public static final String TYPE = "turret";

    /** 索敌射程（格）——武器未定，先设 0：不索敌（保持"不动"状态） */
    public static final double ATTACK_RANGE = 0.0D;

    public EntityTurret(World world) {
        super(world, TYPE);
    }

    public EntityTurret(World world, BlockPos masterPos, EnumFacing facing) {
        super(world, masterPos, facing, TYPE);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(100.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.0D);
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(ATTACK_RANGE);
    }

    /** 武器未定：不索敌（覆盖基类，保持本塔完全静止） */
    @Override
    protected void initEntityAI() {
        // 刻意留空：武器与转向方案确定后再交给基类（删除本覆写即可启用索敌/开火）
    }

    @Override
    protected double getAttackRange() {
        return ATTACK_RANGE;
    }

    /** 俯仰限幅（用户给定）：俯角 25°、仰角 50°；俯仰分组 = gun（模型已按 --pitch gun 生成） */
    @Override
    protected float getPitchMaxDown() {
        return 25.0F;
    }

    @Override
    protected float getPitchMaxUp() {
        return 50.0F;
    }

    @Override
    protected int getFireCooldown() {
        return 20;
    }

    @Override
    protected boolean tryFire(EntityLivingBase target) {
        return false;   // 武器待实现
    }
}
