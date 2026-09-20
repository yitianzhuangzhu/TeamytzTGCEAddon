package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import techguns.TGItems;
import techguns.TGSounds;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.LaserProjectile;

/**
 * 激光炮塔（资产目录 models/Turret/laserturret，贴图 laser_turret.png，128x128）。
 *
 * 武器 = **科技枪激光枪的激光**（{@link LaserProjectile}，贴图/特效/渲染全部复用科技枪，
 * 已由科技枪注册实体与渲染器，本模组直接生成即可）：
 * - 从模型**中间的发射口**射出单束激光
 * - 伤害 16、弹速 100、光束存活 7 tick、冷却 5 tick —— 全部取自科技枪 lasergun 的定义
 *   （{@code TGuns.lasergun}: damage 16.0 / setBulletSpeed(100.0) / minFiretime 5；
 *    TTL 7 见 {@code LaserProjectile.Factory}）
 * - 弹药 = **能量单元**（{@code TGItems.ENERGY_CELL}），每 20 发消耗 1 个
 *
 * 炮口位置（由 bbmodel 分析得出，见 TURRET_GUIDE.md）：
 * 发射口环面 z=-12、X[-3,3]、Y[7,12]，环心 bb=(0, 9.5, -12)
 * → Java 模型空间 = A(0, 9.5, -12) = (0, 14.5, -12)
 */
public class EntityLaserTurret extends EntityBaseTurret {

    /** 炮塔类型标识（对应卡片 NBT turretType） */
    public static final String TYPE = "laser_turret";

    /** 索敌/开火射程（格） */
    public static final double ATTACK_RANGE = 64.0D;

    // ===== 武器参数（取自科技枪 lasergun）=====
    private static final float DAMAGE = 16.0f;
    private static final float SPEED = 100.0f;
    private static final int TTL = 7;
    private static final int FIRE_COOLDOWN = 5;
    /** 伤害衰减：射程内满伤，超出后到 128 格线性衰减到 16（科技枪 lasergun 为 NO_DROP） */
    private static final float DROP_START = 64.0f;
    private static final float DROP_END = 128.0f;
    private static final float DMG_MIN = DAMAGE;

    /** 每消耗一个能量单元可射击的发数 */
    public static final int AMMO_SHOTS_PER_CELL = 20;

    /** 炮口（Java 模型空间像素坐标）
     *  2026-09-20 模型方向修正后重算：原来炮管朝 +Z，作者把 base/connection 两组各绕 Y 转 -180°，
     *  转换器已把该旋转烘焙进元素坐标 → 炮管现朝 -Z（与 BMPT 等一致），发射端面移到 bb z=-18。
     *  端面 bb=(0, 11, -18)（X[-2,2] Y[9,13]）→ Java = A(0, 11, -18) = (0, 13, -18) */
    private static final float[] MUZZLE_PX = {0.0F, 13.0F, -18.0F};
    /** 俯仰旋转中心 = 俯仰分组 connection 的旋转点（bb origin (0,7,-1) → Java (0, 17, -1)） */
    private static final float[] PIVOT_PX = {0.0F, 17.0F, -1.0F};

    /** 俯仰限幅（用户给定）：俯角 22°、仰角 17° */
    @Override
    protected float getPitchMaxDown() {
        return 22.0F;
    }

    @Override
    protected float getPitchMaxUp() {
        return 17.0F;
    }

    public EntityLaserTurret(World world) {
        super(world, TYPE);
    }

    public EntityLaserTurret(World world, BlockPos masterPos, EnumFacing facing) {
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
    protected double getAttackRange() {
        return ATTACK_RANGE;
    }

    @Override
    protected int getFireCooldown() {
        return FIRE_COOLDOWN;
    }

    @Override
    protected boolean tryFire(EntityLivingBase target) {
        if (!consumeAmmoEvery(AMMO_SHOTS_PER_CELL, TGItems.ENERGY_CELL)) {
            return false;
        }
        float aimYaw = this.turretYaw;
        float aimPitch = this.turretPitch;
        double[] muzzle = muzzlePos(MUZZLE_PX, PIVOT_PX);

        // 科技枪激光弹在构造时就 raycast 完伤害（hitscan），起始点事后无法修正：
        // 先把炮塔临时摆到炮口（补偿 eyeHeight 与 -0.1），构造完立刻复位。
        double ox = this.posX, oy = this.posY, oz = this.posZ;
        alignToMuzzleForSpawn(muzzle, aimYaw, aimPitch);
        LaserProjectile beam = new LaserProjectile(this.world, this,
                DAMAGE, SPEED, TTL, 0.0f, DROP_START, DROP_END, DMG_MIN, 0.0f,
                false, EnumBulletFirePos.CENTER);
        restoreFromMuzzle(ox, oy, oz);
        this.world.spawnEntity(beam);

        this.world.playSound(null, this.posX, this.posY, this.posZ,
                TGSounds.LASERGUN_FIRE, SoundCategory.BLOCKS, 3.0F, 1.0F);
        return true;
    }
}
