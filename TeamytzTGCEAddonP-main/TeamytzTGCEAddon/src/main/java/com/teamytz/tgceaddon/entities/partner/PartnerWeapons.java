package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.GatlingBoltProjectile;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import techguns.TGSounds;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 无畏机甲武器模块（v2，M4 —— 左侧转管机炮）。
 *
 * <h3>实现完全照抄项目内已验证的 {@code EntityM1Turret#tryFireMachineGun}</h3>
 * <p>科技枪的 {@code GenericProjectile(World, shooter, ...)} 用<b>射手的
 * {@code rotationYaw}/{@code rotationPitch}</b> 计算弹道方向，所以正确做法是：</p>
 * <ol>
 *   <li>用枪口世界坐标 + 目标点算出 {@code {yaw, pitch}}（局部变量，不用实体朝向）</li>
 *   <li>临时把这两个值写到实体的 {@code rotationYaw}/{@code rotationPitch}</li>
 *   <li>构造弹丸（此刻弹道方向已定）</li>
 *   <li>立刻恢复实体朝向（不能污染下半身朝向）</li>
 *   <li>{@code setPosition(枪口)} + {@code spawnEntity}</li>
 * </ol>
 *
 * <h3>瞄准门控</h3>
 * <p>上半身未对准目标时不射 —— 否则会出现"弹道从侧面飞出去"的观感。
 * 门控用 {@code aimYaw}/{@code aimPitch}（渲染也在用同一对值），所以"看起来对准了"就一定会射。</p>
 */
public class PartnerWeapons {

    private final EntityDreadnoughtPartner entity;

    /** 机炮射击间隔计数 */
    private int gatlingCooldown;
    /** 火焰喷射间隔计数 */
    private int flameCooldown;
    /** 火箭冷却计数 */
    private int rocketCooldown;
    /** 火焰音效播放间隔计数 */
    private int flameSoundCooldown;

    public PartnerWeapons(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    /**
     * 每 tick（服务端）。按距离分派三种武器（PLAN M4/M5）：
     * <ul>
     *   <li>目标 30 格外 → 四联火箭（冷却 120 tick）</li>
     *   <li>目标 10 格内 → 火焰喷射器（持续喷）</li>
     *   <li>其余 → 转管机炮</li>
     * </ul>
     */
    public void tick(EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;
        if (e.world.isRemote) {
            return;
        }
        if (this.rocketCooldown > 0) {
            this.rocketCooldown--;
        }
        if (target == null || !target.isEntityAlive()) {
            this.gatlingCooldown = 0;
            this.flameCooldown = 0;
            this.setFlameActive(false);
            return;
        }
        double dist = e.getDistance(target);

        // ===== 1. 远距离：四联火箭 =====
        if (dist >= DreadnoughtRig.ROCKET_MIN_RANGE && this.rocketCooldown == 0) {
            if (this.tryFireRockets(target, dist)) {
                this.rocketCooldown = DreadnoughtRig.ROCKET_COOLDOWN;
            }
        }

        // ===== 2. 近距离：火焰喷射器 =====
        if (dist <= DreadnoughtRig.FLAME_RANGE) {
            if (this.flameCooldown == 0 && this.tryFireFlame(target)) {
                this.flameCooldown = DreadnoughtRig.FLAME_INTERVAL;
                this.setFlameActive(true);
            } else if (this.flameCooldown > 0) {
                this.flameCooldown--;
            }
        } else if (dist > DreadnoughtRig.FLAME_OFF_RANGE) {
            this.setFlameActive(false);   // 离开滞回范围才关火
        }

        // ===== 3. 中距离：转管机炮 =====
        if (dist > DreadnoughtRig.FLAME_RANGE && dist < DreadnoughtRig.ROCKET_MIN_RANGE) {
            this.setFlameActive(false);
            if (this.gatlingCooldown > 0) {
                this.gatlingCooldown--;
            } else if (e.isGatlingReady()) {
                // 机械逻辑：只有机炮进入"持续转动"状态才允许开火
                if (this.tryFireGatling(target)) {
                    this.gatlingCooldown = DreadnoughtRig.GATLING_INTERVAL;
                }
            }
        }
    }

    /** 火焰激活状态同步到客户端（用于左臂抬起的渲染） */
    private void setFlameActive(boolean active) {
        EntityDreadnoughtPartner e = this.entity;
        if (e.flameActive != active) {
            e.flameActive = active;
        }
    }

    /** @return true = 打出了一发 */
    private boolean tryFireGatling(EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // 枪口世界坐标：与渲染使用同一套变换（DreadnoughtRig.muzzleWorld）
        Vec3d muzzle = DreadnoughtRig.muzzleWorld(e,
                DreadnoughtRig.MUZZLE_GUN, DreadnoughtRig.PIVOT_MINIGUN, e.aimYaw, e.aimPitch);

        // 目标瞄准点：身体中段（与瞄准计算一致）
        Vec3d aim = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);

        double dx = aim.x - muzzle.x;
        double dy = aim.y - muzzle.y;
        double dz = aim.z - muzzle.z;
        double horiz = MathHelper.sqrt(dx * dx + dz * dz);
        float wantYaw = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        // MC 约定：rotationPitch 负值 = 向上
        float wantPitch = (float) (-(MathHelper.atan2(dy, Math.max(horiz, 0.01D)) * 180.0D / Math.PI));

        // 瞄准门控：上半身还没转到目标方向就不射
        float aimPitchMc = -e.aimPitch;   // 我们的 aimPitch 正=抬，转成 MC 的负=上
        float dyaw = MathHelper.wrapDegrees(e.aimYaw - wantYaw);
        float dpitch = aimPitchMc - wantPitch;
        if (Math.abs(dyaw) > DreadnoughtRig.AIM_YAW_TOL || Math.abs(dpitch) > DreadnoughtRig.AIM_PITCH_TOL) {
            return false;
        }

        // 用射手的 rotationYaw/Pitch 决定弹道方向 → 临时设置、立刻恢复
        // 0.78.1：**必须改 rotationYawHead，不是 rotationYaw**。
        // 反编译 techguns GenericProjectile 确认：它的 initProjectile 读的是
        // EntityLivingBase.field_70759_as（= rotationYawHead，头部朝向），
        // 而不是 field_70177_z（rotationYaw）。改错字段 → 弹丸用旧朝向飞出去，
        // 表现为"枪口朝目标、子弹飞向别处"。项目里 M1 机枪也是改 rotationYawHead。
        float keepYawHead = e.rotationYawHead;
        float keepPitch = e.rotationPitch;
        GatlingBoltProjectile bullet;
        try {
            e.rotationYawHead = wantYaw;
            e.rotationPitch = wantPitch;
            bullet = new GatlingBoltProjectile(e.world, e,
                    DreadnoughtRig.GATLING_DAMAGE, DreadnoughtRig.GATLING_SPEED, DreadnoughtRig.GATLING_TTL,
                    DreadnoughtRig.GATLING_SPREAD, 0.0F, 0.0F, 0.0F, 0.5F, false, EnumBulletFirePos.CENTER);
        } finally {
            e.rotationYawHead = keepYawHead;
            e.rotationPitch = keepPitch;
        }

        // 0.81.1：枪口闪光改用**科技枪自己的 FX 系统**（PacketSpawnParticle），
        // 与玩家开枪时的枪口闪光同源，观感统一；不再用原版 EnumParticleTypes.FLAME。
        techguns.TGPackets.wrapper.sendToAllAround(
                new techguns.packets.PacketSpawnParticle("MuzzleFlash",
                        muzzle.x, muzzle.y, muzzle.z),
                techguns.TGPackets.targetPointAroundEnt(this.entity, 64.0F));
        bullet.setPosition(muzzle.x, muzzle.y, muzzle.z);
        e.world.spawnEntity(bullet);

        e.world.playSound(null, muzzle.x, muzzle.y, muzzle.z,
                TGSounds.LMG_FIRE, SoundCategory.HOSTILE, 1.6F, 1.0F + e.world.rand.nextFloat() * 0.1F);

        // 0.94.1：枪口闪光（动态光源）。只在客户端生成，光强 15、时长 4 tick
        // —— 与爆弹枪 / M1 炮塔 / BMPT 完全一致的基准参数。
        com.teamytz.tgceaddon.entities.EntityMuzzleLight.spawnFlash(
                e.world, muzzle.x, muzzle.y, muzzle.z, 15, com.teamytz.tgceaddon.client.fx.TracerHelper.FLASH_TICKS);

        this.gatlingCooldown = DreadnoughtRig.GATLING_INTERVAL;
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            // 诊断：把枪口换算到**机体坐标系**，x>0 表示机体右侧，可直接对照模型判断左右手
            double mdx = muzzle.x - e.posX;
            double mdz = muzzle.z - e.posZ;
            double rad = Math.toRadians(e.rotationYaw);
            double bodyRight = mdx * Math.cos(rad) + mdz * Math.sin(rad);
            double bodyFwd = -mdx * Math.sin(rad) + mdz * Math.cos(rad);
            TGCEAddon.getLogger().info("[机甲][机炮] 开火 目标={} 机体=({},{},{}) 机体yaw={} 枪口相对=(右{} 前{} 高{}) yaw={} pitch={}",
                    target.getName(),
                    String.format("%.2f", e.posX), String.format("%.2f", e.posY), String.format("%.2f", e.posZ),
                    String.format("%.1f", e.rotationYaw),
                    String.format("%.2f", bodyRight), String.format("%.2f", bodyFwd),
                    String.format("%.2f", muzzle.y - e.posY),
                    String.format("%.1f", wantYaw), String.format("%.1f", wantPitch));
        }
        return true;
    }

    // ==================================================================
    // 火焰喷射器（左臂，近距离；参数与科技枪原版火焰喷射器一致）
    // ==================================================================

    /**
     * 发射一发火焰。
     *
     * <p>参数照科技枪原版 Flamethrower：伤害 8、速度 0.5、存活 16 tick、
     * 散布 0.05、距离衰减 4~16 格（最低 4）、重力 0.01。</p>
     */
    private boolean tryFireFlame(EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;
        Vec3d muzzle = DreadnoughtRig.muzzleWorld(e,
                DreadnoughtRig.MUZZLE_FLAME, DreadnoughtRig.PIVOT_ARM_L, e.aimYaw, e.aimPitch);

        Vec3d aim = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
        double dx = aim.x - muzzle.x;
        double dy = aim.y - muzzle.y;
        double dz = aim.z - muzzle.z;
        double horiz = MathHelper.sqrt(dx * dx + dz * dz);
        float wantYaw = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        float wantPitch = (float) (-(MathHelper.atan2(dy, Math.max(horiz, 0.01D)) * 180.0D / Math.PI));

        float keepYawHead = e.rotationYawHead;
        float keepPitch = e.rotationPitch;
        techguns.entities.projectiles.FlamethrowerProjectile flame;
        try {
            e.rotationYawHead = wantYaw;
            e.rotationPitch = wantPitch;
            flame = new techguns.entities.projectiles.FlamethrowerProjectile(e.world, e,
                    DreadnoughtRig.FLAME_DAMAGE, DreadnoughtRig.FLAME_SPEED, DreadnoughtRig.FLAME_TTL,
                    DreadnoughtRig.FLAME_SPREAD, DreadnoughtRig.FLAME_DROP_START,
                    DreadnoughtRig.FLAME_DROP_END, DreadnoughtRig.FLAME_DROP_MIN,
                    0.0F, false, EnumBulletFirePos.CENTER, DreadnoughtRig.FLAME_GRAVITY);
        } finally {
            e.rotationYawHead = keepYawHead;
            e.rotationPitch = keepPitch;
        }
        flame.setPosition(muzzle.x, muzzle.y, muzzle.z);
        e.world.spawnEntity(flame);

        // 0.94.1：火焰喷射器的动态光源（客户端；光强 7 = 曳光同档，为火箭的一半）
        com.teamytz.tgceaddon.client.fx.TracerHelper.light(e.world, muzzle.x, muzzle.y, muzzle.z);

        // 0.83.0 音效：科技枪火焰喷射器音效，每 4 tick 播一次（每 tick 播会糊成噪音）
        if (--this.flameSoundCooldown <= 0) {
            this.flameSoundCooldown = DreadnoughtRig.FLAME_SOUND_INTERVAL;
            e.world.playSound(null, muzzle.x, muzzle.y, muzzle.z,
                    TGSounds.FLAMETHROWER_FIRE, SoundCategory.HOSTILE, 1.4F,
                    0.95F + e.world.rand.nextFloat() * 0.1F);
        }
        return true;
    }

    // ==================================================================
    // 四联火箭（顶部发射器，远距离）
    // ==================================================================

    /**
     * 发射一枚火箭（制导）。参数照项目里已验收的 EntityRolandTurret：
     * 只把伤害降到 40、爆炸半径按 PLAN 收小，且不破坏地形。
     */
    private boolean tryFireRockets(EntityLivingBase target, double dist) {
        EntityDreadnoughtPartner e = this.entity;
        Vec3d muzzle = DreadnoughtRig.muzzleWorld(e,
                DreadnoughtRig.MUZZLE_ROCKET, DreadnoughtRig.PIVOT_BODY, e.aimYaw, e.aimPitch);

        float keepYawHead = e.rotationYawHead;
        float keepPitch = e.rotationPitch;
        com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile missile;
        try {
            Vec3d aim = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
            double dx = aim.x - muzzle.x;
            double dy = aim.y - muzzle.y;
            double dz = aim.z - muzzle.z;
            double horiz = MathHelper.sqrt(dx * dx + dz * dz);
            // 0.83.0：**垂直发射**。火箭先从发射筒冲天而起，再由制导（4°/tick）转向目标，
            // 这样才是"垂发导弹"的观感；直接朝目标射会像炮弹。
            // 水平朝向仍指向目标（决定转向平面），仰角固定为接近垂直向上。
            e.rotationYawHead = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
            e.rotationPitch = DreadnoughtRig.ROCKET_LAUNCH_PITCH;
            missile = new com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile(e.world, e,
                    DreadnoughtRig.ROCKET_DAMAGE, DreadnoughtRig.ROCKET_SPEED, DreadnoughtRig.ROCKET_TTL,
                    0.02F, DreadnoughtRig.ROCKET_DROP_START, DreadnoughtRig.ROCKET_DROP_END,
                    DreadnoughtRig.ROCKET_DROP_MIN, 0.25F, false,
                    EnumBulletFirePos.CENTER, DreadnoughtRig.ROCKET_BLAST, 0.0F,
                    target.getEntityId(), true,
                    DreadnoughtRig.ROCKET_BLAST, DreadnoughtRig.ROCKET_BLAST_MIN, 6.0F, 12.0F, false);
        } finally {
            e.rotationYawHead = keepYawHead;
            e.rotationPitch = keepPitch;
        }
        // 0.84.0：垂发导弹需要更强的转向（默认 4°/tick 会绕出大圈）
        missile.setTurnRateDegPerTick(DreadnoughtRig.ROCKET_TURN_DEG_PER_TICK);
        missile.setPosition(muzzle.x, muzzle.y, muzzle.z);
        e.world.spawnEntity(missile);

        // 0.83.0 音效：科技枪火箭发射音效
        e.world.playSound(null, muzzle.x, muzzle.y, muzzle.z,
                TGSounds.ROCKET_FIRE, SoundCategory.HOSTILE, 2.0F, 1.0F);
        return true;
    }
}