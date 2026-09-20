package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 激光炮塔 Mk.1（资产目录 models/Turret/laserturretMark1，贴图 laser_turret_mark1.png，256x256）。
 *
 * 当前阶段：只完成模型 / 贴图 / 卡片接入——**无索敌与开火逻辑**。
 * 待办同 {@link EntityTurret}。与激光炮塔的区别（射程/伤害/弹药）待设计确定。
 * 卡片类型 "laser_turret_mk1"。
 */
public class EntityLaserTurretMark1 extends EntityBaseTurret {

    /** 炮塔类型标识（对应卡片 NBT turretType） */
    public static final String TYPE = "laser_turret_mk1";

    /** 索敌/开火射程（格）——占位值，武器确定后按设计调整 */
    public static final double ATTACK_RANGE = 96.0D;

    public EntityLaserTurretMark1(World world) {
        super(world, TYPE);
    }

    public EntityLaserTurretMark1(World world, BlockPos masterPos, EnumFacing facing) {
        super(world, masterPos, facing, TYPE);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(120.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.0D);
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(ATTACK_RANGE);
    }

    @Override
    protected void initEntityAI() {
        // 暂无 AI，见类注释
    }
}
