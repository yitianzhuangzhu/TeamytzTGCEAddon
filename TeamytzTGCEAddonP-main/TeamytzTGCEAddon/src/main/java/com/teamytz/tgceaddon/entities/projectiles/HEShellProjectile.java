package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import techguns.TGPackets;
import techguns.Techguns;
import techguns.damagesystem.TGDamageSource;
import techguns.damagesystem.TGExplosion;
import techguns.deatheffects.EntityDeathUtils.DeathType;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.packets.PacketSpawnParticle;

/**
 * HE（高爆弹）—— 普通炮塔的两种弹药之一。
 *
 * 行为：命中方块或生物时**就地爆炸**，爆炸本身很小（杀伤半径小），
 * 但**实体杀伤范围很大**（次级半径 6 格内衰减杀伤），并且**有下坠**（抛物线弹道）。
 *
 * 实现要点：
 * - **爆炸视觉与 BMPT 机炮炮弹完全同一套**（{@link CannonShellProjectile#explode}）：
 *   服务端建一个**原版 `Explosion`** 并 `doExplosionA() + doExplosionB(false)` ——
 *   真正让玩家"看得见爆炸"的是这个原版爆炸（粒子 + 音效），
 *   再叠一个科技枪 FX 包 `MiningChargeBlockExplosion` 做装饰。
 *   （0.27/0.28.0 只发科技枪粒子包，实测本整合包里看不到，所以统一到 BMPT 的做法。）
 * - 爆炸**伤害**另外用科技枪 {@link TGExplosion}：小半径满伤 + 大半径递减杀伤（6 格），
 *   并对每个候选生物做视线检测（躲在墙后不受伤）；破方块系数 0 = 不破坏地形。
 *   （原版 Explosion 只负责 2 格内的近距离伤害/击退，两者叠加在近距离更狠，与机炮手感一致。）
 * - `BLOCK_DAMAGE_FACTOR = 0` → 不破坏方块（只炸生物）；想炸出弹坑就调到 0.05~0.15。
 * - 下坠、炮口烟、尾迹都在父类 {@link TurretShellProjectile} 里（与机炮炮弹同一套做法）。
 */
public class HEShellProjectile extends TurretShellProjectile {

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

    /** 原版爆炸的视觉半径（格）：与机炮炮弹的 EXPLOSION_RADIUS 同量级，负责"看得见的炸" */
    public static final float EXPLOSION_FX_RADIUS = 2.5F;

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

    /** 抛物线弹道（下坠由父类统一施加，客户端同样要减，见 TurretShellProjectile 注释） */
    @Override
    protected double getShellGravity() {
        return GRAVITY;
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

    /** 爆炸：原版爆炸（视觉/音效，与 BMPT 机炮同一套）+ 科技枪 TGExplosion（大半径杀伤） */
    protected void explodeAt(Vec3d hit) {
        explodeAt(hit.x, hit.y, hit.z);
    }

    protected void explodeAt(double x, double y, double z) {
        if (!this.world.isRemote) {
            // ===== 1. 爆炸视觉 + 音效：原版 Explosion（**这就是 BMPT 机炮炮弹的做法**）=====
            // 不加这一句只发科技枪粒子包的话，本整合包里根本看不到爆炸（0.27~0.28.0 的实测结论）。
            // 不破坏方块、不引火（后两个 false），只用它产生爆炸粒子、音效与 2 格内的近距离伤害/击退。
            Explosion fx = new Explosion(this.world, this, x, y, z, EXPLOSION_FX_RADIUS, false, false);
            fx.doExplosionA();
            fx.doExplosionB(false);

            // ===== 2. 科技枪 FX（装饰，与机炮炮弹一致）=====
            TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("MiningChargeBlockExplosion", x, y, z),
                    TGPackets.targetPointAroundEnt(this, 100.0F));

            // ===== 3. 大范围杀伤：科技枪 TGExplosion（小半径满伤 + 到 6 格递减，带视线遮挡判定）=====
            // doExplosion(false)：音效已经由上面的原版爆炸播过了，别放两遍
            TGExplosion blast = new TGExplosion(this.world, this.shooter, this, x, y, z,
                    PRIMARY_DAMAGE, SECONDARY_DAMAGE, PRIMARY_RADIUS, SECONDARY_RADIUS, BLOCK_DAMAGE_FACTOR);
            blast.setDmgSrc(this.getProjectileDamageSource());
            blast.doExplosion(false);
        } else {
            Techguns.proxy.createLightPulse(x, y, z, 5, 15, 3.0F, 0.5F, 1.0F, 0.9F, 0.5F);
        }
        this.setDead();
    }
}
