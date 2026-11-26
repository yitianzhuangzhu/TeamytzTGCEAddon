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

    public BoltProjectile(World worldIn) {
        super(worldIn);
    }

    public BoltProjectile(World worldIn, double posX, double posY, double posZ, float yaw, float pitch,
            float damage, float speed, int TTL, float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
            float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(worldIn, posX, posY, posZ, yaw, pitch, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration,
                blockdamage, firePos);
    }

    /** 枪口相对眼睛的偏移（第一人称枪在屏幕右下，弹丸必须也从那里出来） */
    private static final double MUZZLE_RIGHT = 0.28D;
    private static final double MUZZLE_DOWN = 0.22D;

    public BoltProjectile(World par2World, EntityLivingBase p, float damage, float speed, int TTL,
            float spread, float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration, boolean blockdamage,
            EnumBulletFirePos firePos) {
        super(par2World, p, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage, firePos);
        // 0.75.2：科技枪的 initProjectile 把弹丸放在**眼睛高度**（日志实测 dy=1.52），
        // 但第一人称的枪在屏幕右下角，于是"弹丸从屏幕中心/上方飞出" = 位置错误的观感。
        // 这里把出生点挪到枪口：向右 MUZZLE_RIGHT、向下 MUZZLE_DOWN（沿玩家朝向的右向量）。
        if (p != null) {
            double rad = Math.toRadians(p.rotationYaw);
            // MC 约定：yaw 时前方 = (-sin, cos)，右侧 = (cos, sin)
            double rightX = Math.cos(rad);
            double rightZ = Math.sin(rad);
            double newX = this.posX + rightX * MUZZLE_RIGHT;
            double newY = this.posY - MUZZLE_DOWN;
            double newZ = this.posZ + rightZ * MUZZLE_RIGHT;
            this.setPosition(newX, newY, newZ);
            this.lastTickPosX = newX;
            this.lastTickPosY = newY;
            this.lastTickPosZ = newZ;
        }
        // 诊断（前 5 次）
        if (p != null && spawnLogCount < 5) {
            spawnLogCount++;
            String msg = String.format(
                    "[爆弹][发射] 玩家=(%.2f,%.2f,%.2f) 眼睛=%.2f 弹丸=(%.2f,%.2f,%.2f) 差值=(%.2f,%.2f,%.2f) firePos=%s",
                    p.posX, p.posY, p.posZ, p.getEyeHeight(),
                    this.posX, this.posY, this.posZ,
                    this.posX - p.posX, this.posY - p.posY, this.posZ - p.posZ, firePos);
            com.teamytz.tgceaddon.TGCEAddon.getLogger().info(msg);
        }
    }

    /** 发射诊断计数（避免刷屏） */
    private static int spawnLogCount = 0;
    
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
        if (!this.world.isRemote) {
            // 发送爆炸粒子效果
            TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("MiningChargeBlockExplosion", x, y, z), 
                TGPackets.targetPointAroundEnt(this, 100.0f));
            
            // 创建爆炸 - 小型爆炸，不破坏方块
            Explosion exp = new Explosion(world, this, x, y, z, 1.0f, false, false);
            exp.doExplosionA();
            exp.doExplosionB(false);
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
