package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 闪电炮塔（资产目录 models/Turret/lightningturret，贴图 lightning_turret.png，128x128）。
 *
 * 当前阶段：只完成模型 / 贴图 / 卡片接入——**无索敌与开火逻辑**。
 * 待办同 {@link EntityTurret}：索敌 AI、开火 AI（闪电/连锁伤害待定）、俯仰组。
 * 卡片类型 "lightning_turret"。
 */
public class EntityLightningTurret extends EntityBaseTurret {

    /** 炮塔类型标识（对应卡片 NBT turretType） */
    public static final String TYPE = "lightning_turret";

    /** 索敌/开火射程（格）——占位值，武器确定后按设计调整 */
    public static final double ATTACK_RANGE = 80.0D;

    public EntityLightningTurret(World world) {
        super(world, TYPE);
    }

    public EntityLightningTurret(World world, BlockPos masterPos, EnumFacing facing) {
        super(world, masterPos, facing, TYPE);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(100.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.0D);
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(ATTACK_RANGE);
    }

    @Override
    protected void initEntityAI() {
        // 暂无 AI，见类注释
    }
}
