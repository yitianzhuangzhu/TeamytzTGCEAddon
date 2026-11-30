package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import techguns.TGPackets;
import techguns.Techguns;
import techguns.api.damagesystem.DamageType;
import techguns.damagesystem.TGDamageSource;
import techguns.deatheffects.EntityDeathUtils.DeathType;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;
import techguns.items.guns.GenericGun;
import techguns.items.guns.IProjectileFactory;
import techguns.items.guns.ammo.DamageModifier;
import techguns.packets.PacketSpawnParticle;

public class BoltProjectile extends GenericProjectile {

    /** 引爆诊断开关（排查"命中方块无特效"用） */
    public static boolean DEBUG_EXPLODE = true;
    /** 引爆诊断计数（前 5 次） */
    private static int explodeLogCount = 0;

    public BoltProjectile(World worldIn) {
        super(worldIn);
    }

    public BoltProjectile(World worldIn, double posX, double posY, double posZ, float yaw, float pitch,
            float damage, float speed, int TTL, float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
            float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(worldIn, posX, posY, posZ, yaw, pitch, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration,
                blockdamage, firePos);
    }

    public BoltProjectile(World par2World, EntityLivingBase p, float damage, float speed, int TTL,
            float spread, float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration, boolean blockdamage,
            EnumBulletFirePos firePos) {
        super(par2World, p, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage, firePos);
        // 0.76.2：**不再在实体层做枪口偏移**。
        // 之前 setPosition 挪出生点会污染弹道起点（而且服务端改位置时 spawn 包已发出，
        // 客户端首帧仍在旧位置 → 观感上"从更高处飞出"、第三人称还会穿到地面下方）。
        // 出生点完全交给科技枪的 initProjectile（眼睛位置），视觉需求只在渲染层处理。
    }
    
    @Override
    protected TGDamageSource getProjectileDamageSource() {
        TGDamageSource src = TGDamageSource.causeExplosionDamage(this, this.shooter, DeathType.GORE);
        src.goreChance = 1.0f;
        src.knockbackMultiplier = 3.0f;
        return src;
    }

    @Override
    protected void onHitEffect(EntityLivingBase ent, RayTraceResult raytraceResultIn) {
        // 撞击时爆炸
        this.explode(raytraceResultIn.hitVec.x, raytraceResultIn.hitVec.y, raytraceResultIn.hitVec.z);
    }

    @Override
    protected void hitBlock(RayTraceResult raytraceResultIn) {
        // 击中方块时爆炸
        this.explode(raytraceResultIn.hitVec.x, raytraceResultIn.hitVec.y, raytraceResultIn.hitVec.z);
    }

    /**
     * 0.73.2：**取消穿透**。爆弹是爆炸弹药，命中任何方块都应立即引爆 ——
     * 穿过树叶会让它在树冠里穿出去再炸，观感和设计都不对。
     * 这里直接走父类（命中即爆）。
     */
    @Override
    protected void onHit(RayTraceResult raytraceResultIn) {
        super.onHit(raytraceResultIn);
    }
    
    protected void explode(double x, double y, double z) {
        if (DEBUG_EXPLODE && explodeLogCount < 5 && !this.world.isRemote) {
            explodeLogCount++;
            com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                    "[爆弹][引爆] 类型={} 坐标=({},{},{})",
                    this.getClass().getSimpleName(),
                    String.format("%.2f", x), String.format("%.2f", y), String.format("%.2f", z));
        }
        if (!this.world.isRemote) {
            // 科技枪特效包
            TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("MiningChargeBlockExplosion", x, y, z),
                TGPackets.targetPointAroundEnt(this, 100.0f));

            // 0.89.0：doExplosionB 参数是 **spawnParticles**，之前传 false = 不生成任何爆炸粒子，
            // 所以"命中方块没有爆炸特效"（只有科技枪那层粒子，命中实体时因为其他特效盖过才显得有）。
            // 改成 true：原版爆炸烟雾/火花会通过 SPacketExplosion 发给客户端。
            Explosion exp = new Explosion(world, this, x, y, z, 1.0f, false, false);
            exp.doExplosionA();
            exp.doExplosionB(true);
        } else {
            // 客户端播放闪光效果
            Techguns.proxy.createLightPulse(x, y, z, 5, 15, 3.0f, 0.5f, 1f, 0.9f, 0.5f);
        }
        this.setDead();
    }
    
    public static class Factory implements IProjectileFactory<BoltProjectile> {
        
        protected DamageModifier mod = new DamageModifier().setDmg(1.15f, 0f);
        
        @Override
        public DamageModifier getDamageModifier() {
            return mod;
        }
        
        @Override
        public BoltProjectile createProjectile(GenericGun gun, World world, EntityLivingBase p,
                float damage, float speed, int TTL, float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                float penetration, boolean blockdamage, EnumBulletFirePos firePos, float radius, double gravity) {
            return new BoltProjectile(world, p, mod.getDamage(damage), speed, TTL, spread, 
                dmgDropStart, dmgDropEnd, mod.getDamage(dmgMin), penetration, blockdamage, firePos);
        }

        @Override
        public DamageType getDamageType() {
            return DamageType.EXPLOSION;
        }
    }
}