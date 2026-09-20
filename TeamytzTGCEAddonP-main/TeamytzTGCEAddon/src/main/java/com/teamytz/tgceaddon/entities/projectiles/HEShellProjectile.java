package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import techguns.TGPackets;
import techguns.Techguns;
import techguns.damagesystem.TGDamageSource;
import techguns.damagesystem.TGExplosion;
import techguns.deatheffects.EntityDeathUtils.DeathType;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;
import techguns.packets.PacketSpawnParticle;
import com.teamytz.tgceaddon.util.ModParticles;

/**
 * HE（高爆弹）—— 普通炮塔的两种弹药之一。
 *
 * 行为：命中方块或生物时**就地爆炸**，爆炸本身很小（杀伤半径小），
 * 但**实体杀伤范围很大**（次级半径 6 格内衰减杀伤），并且**有下坠**（抛物线弹道）。
 *
 * 实现要点：
 * - 爆炸伤害用**科技枪自己的 {@link TGExplosion}**（techguns 的爆炸方式）：
 *   构造参数 (primaryDamage, secondaryDamage, primaryRadius, secondaryRadius, blockDamageFactor)
 *   正好表达"小半径满伤 + 大半径递减杀伤 + 是否破方块"三件事，
 *   并且它会对每个候选生物做**视线检测**——躲在墙后的不会被炸到。
 * - `BLOCK_DAMAGE_FACTOR = 0` → 不破坏方块（只炸生物）；想炸出弹坑就调到 0.05~0.15。
 * - 下坠是**自己加的**：techguns 的 `GenericProjectile.gravity` 字段是包级私有，
 *   子类（在别的包里）改不了，所以在 {@link #onUpdate()} 里手动给 motionY 减速度。
 *   **两端都减**：客户端不接收速度包（`setVelocity` 被 techguns 置空），
 *   弹道完全靠本地积分，少减一侧就会出现"客户端弹道和服务端不一样"的鬼影。
 * - 视觉用科技枪的爆炸粒子包 + 客户端光脉冲（与机炮炮弹同一套表现）。
 */
public class HEShellProjectile extends GenericProjectile {

    // ===== 爆炸参数（调这几个数就能改手感）=====
    /** 主杀伤半径（格）：半径内造成全额伤害 */
    public static final double PRIMARY_RADIUS = 2.0D;
    /** 次级杀伤半径（格）：**"实体杀伤范围很大"就是这个值**，边缘处伤害降到 SECONDARY_DAMAGE */
    public static final double SECONDARY_RADIUS = 6.0D;
    /** 主杀伤伤害（主半径内的伤害，与直击伤害叠加） */
    public static final double PRIMARY_DAMAGE = 40.0D;
    /** 次级杀伤伤害（次级半径边缘的伤害，中间线性插值） */
    public static final double SECONDARY_DAMAGE = 6.0D;
    /** 破方块系数：0 = 不破坏方块（默认）；>0.01 才会破坏地形 */
    public static final double BLOCK_DAMAGE_FACTOR = 0.0D;

    // ===== 弹道 =====
    /** 每 tick 的下坠速度（格/tick²）：**"有下坠"就是这个值**；0 = 直线弹道。
     *  下坠量 ≈ GRAVITY × t² / 2（t = 飞行 tick 数），默认 0.01 → 20 tick(≈100 格) 下坠约 2 格 */
    public static final double GRAVITY = 0.01D;

    // ===== 炮塔开火时的参考参数（供 EntityTurret 取用，避免两边数值走散）=====
    public static final float RECOMMENDED_DAMAGE = 30.0F;
    public static final float RECOMMENDED_SPEED = 4.0F;
    public static final int RECOMMENDED_TTL = 60;

    // ===== 爆炸视觉（原版粒子）颗粒数：调这几个数就改爆炸的"大小感" =====
    /** EXPLOSION_LARGE（中号爆团）数量 */
    private static final int FX_LARGE = 3;
    /** SMOKE_LARGE（大烟）数量 */
    private static final int FX_SMOKE_LARGE = 12;
    /** SMOKE_NORMAL（小烟）数量 */
    private static final int FX_SMOKE_NORMAL = 20;
    /** EXPLOSION_NORMAL（白点闪光）数量 */
    private static final int FX_FLASH = 8;

    public HEShellProjectile(World worldIn) {
        super(worldIn);
    }

    public HEShellProjectile(World worldIn, double posX, double posY, double posZ, float yaw, float pitch,
            float damage, float speed, int TTL, float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
            float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(worldIn, posX, posY, posZ, yaw, pitch, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin,
                penetration, blockdamage, firePos);
    }

    public HEShellProjectile(World par2World, EntityLivingBase p, float damage, float speed, int TTL,
            float spread, float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration, boolean blockdamage,
            EnumBulletFirePos firePos) {
        super(par2World, p, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage, firePos);
    }

    /** 抛物线弹道：每 tick 往下加一点（客户端同样要加，见类注释） */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (GRAVITY != 0.0D && !this.isDead) {
            this.motionY -= GRAVITY;
        }
    }

    @Override
    protected TGDamageSource getProjectileDamageSource() {
        TGDamageSource src = TGDamageSource.causeExplosionDamage(this, this.shooter, DeathType.GORE);
        src.goreChance = 1.0F;
        src.knockbackMultiplier = 3.0F;
        return src;
    }

    /** 打中生物：先由父类结算直击伤害，这里再触发爆炸 */
    @Override
    protected void onHitEffect(EntityLivingBase ent, RayTraceResult raytraceResultIn) {
        explodeAt(raytraceResultIn.hitVec);
    }

    /** 打中方块：直接爆炸（父类的跳弹逻辑在 hitBlock 之后跑，此时已 setDead，不会真的跳弹） */
    @Override
    protected void hitBlock(RayTraceResult raytraceResultIn) {
        explodeAt(raytraceResultIn.hitVec);
    }

    /** 爆炸：科技枪爆炸粒子 + TGExplosion（小半径满伤 + 大半径杀伤，不破方块） */
    protected void explodeAt(Vec3d hit) {
        explodeAt(hit.x, hit.y, hit.z);
    }

    protected void explodeAt(double x, double y, double z) {
        if (!this.world.isRemote) {
            // ===== 1. 爆炸视觉（原版粒子，主要的"看得见"来源）=====
            // 服务端广播 512 格（ModParticles 走 WorldServer 的 longDistance 重载），
            // 炮塔射程 64 格，远距离命中时玩家离爆点几十格也照样看得见。
            ModParticles.burst(this.world, EnumParticleTypes.EXPLOSION_HUGE, x, y, z, 1, 0.0D, 0.0D);
            ModParticles.burst(this.world, EnumParticleTypes.EXPLOSION_LARGE, x, y, z, FX_LARGE, 0.9D, 0.0D);
            ModParticles.burst(this.world, EnumParticleTypes.SMOKE_LARGE, x, y, z, FX_SMOKE_LARGE, 1.1D, 0.02D);
            ModParticles.burst(this.world, EnumParticleTypes.SMOKE_NORMAL, x, y, z, FX_SMOKE_NORMAL, 1.8D, 0.04D);
            ModParticles.burst(this.world, EnumParticleTypes.EXPLOSION_NORMAL, x, y, z, FX_FLASH, 0.6D, 0.05D);

            // ===== 2. 科技枪 FX（装饰；实测本整合包里不一定显示，缺了不影响可见性）=====
            TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("MiningChargeBlockExplosion", x, y, z),
                    TGPackets.targetPointAroundEnt(this, 100.0F));

            // ===== 3. 伤害：科技枪 TGExplosion（小半径满伤 + 大半径递减杀伤，不破方块）=====
            TGExplosion blast = new TGExplosion(this.world, this.shooter, this, x, y, z,
                    PRIMARY_DAMAGE, SECONDARY_DAMAGE, PRIMARY_RADIUS, SECONDARY_RADIUS, BLOCK_DAMAGE_FACTOR);
            blast.setDmgSrc(this.getProjectileDamageSource());
            blast.doExplosion(true);
        } else {
            Techguns.proxy.createLightPulse(x, y, z, 5, 15, 3.0F, 0.5F, 1.0F, 0.9F, 0.5F);
        }
        this.setDead();
    }
}
