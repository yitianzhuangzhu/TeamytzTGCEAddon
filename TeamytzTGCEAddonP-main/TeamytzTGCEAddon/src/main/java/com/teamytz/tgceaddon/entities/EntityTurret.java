package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 基础炮塔（资产目录 models/Turret/turret，贴图 turret.png，256x256）。
 *
 * 当前阶段：只完成模型 / 贴图 / 卡片接入——**无索敌与开火逻辑**，
 * 生成后朝向结构方向静静立在基座上（外观验收用）。
 *
 * 待办（武器效果与俯仰确定后实现，见 TURRET_GUIDE.md）：
 * - initEntityAI()：索敌（TurretEntityAINearestAttackableTarget 或自研扫描）
 * - 开火 AI：能量/弹药检查（master.consumeTurretPower/hasXxxAmmo）、炮口对准容差
 * - 俯仰：模型里确定俯仰组后，在渲染器/模型里加 renderTurret(...)
 * - 卡片类型 "turret"，与 TurretRegistry 注册的工厂一致
 */
public class EntityTurret extends EntityBaseTurret {

    /** 炮塔类型标识（对应卡片 NBT turretType） */
    public static final String TYPE = "turret";

    /** 索敌/开火射程（格）——占位值，武器确定后按设计调整 */
    public static final double ATTACK_RANGE = 48.0D;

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
        // 炮塔不动
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.0D);
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(ATTACK_RANGE);
    }

    @Override
    protected void initEntityAI() {
        // 暂无 AI：模型/贴图/卡片验收阶段不需要索敌与开火。
        // 实现武器逻辑时在此注册 targetTasks（索敌）与 tasks（开火），
        // 开火 AI 记得 setMutexBits(0)，否则会被其他 mod 注入的常驻任务互斥拦截（历史问题）。
    }
}
