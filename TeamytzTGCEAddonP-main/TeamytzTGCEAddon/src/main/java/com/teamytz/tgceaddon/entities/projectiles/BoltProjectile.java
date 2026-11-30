package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.block.state.IBlockState;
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

    /**
     * 曳光 FX 名（定义在 assets/tgceaddon/particles/tracer.txt）。
     *
     * <h3>设计要点（0.93.1 记录）</h3>
     * <p><b>我们要的曳光粒子是"跟着弹药一起飞"的</b> —— 贴在弹丸身后连成一条光带，
     * 弹丸飞到哪光带到哪、命中即消失。</p>
     * <p>这与科技枪自带的 {@code RocketLauncherExhaust} 不同：那套是粒子<i>留在原地</i>慢慢淡出，
     * 因为火箭速度慢（1~3 格/tick）且飞得久，原地留存就够形成轨迹；
     * 我们的子弹 5~6 格/tick，粒子若留在原地会断成一串不相连的点。</p>
     * <p>实现手段：用 {@code ClientProxy.createFXOnEntity} 把整个粒子系统一次性附着到弹丸实体上，
     * 由系统随实体移动持续产出粒子并用 prev/next 链连成 ribbon。</p>
     *
     * <p><b>必须全小写</b>：科技枪的 FX 解析器会把配置里的块名统一 toLowerCase 后放入 FXList，
     * 所以配置写 {@code TGCE_TRACER}，注册后实际键是 {@code tgce_tracer}。
     * 用大写查表会拿到 null → createFX 静默返回空 → 看不到任何效果。</p>
     */
    public static final String TRACER_FX = com.teamytz.tgceaddon.client.fx.TracerHelper.FX_THICK;

    /**
     * 是否为本发弹丸生成曳光尾迹（客户端渲染用）。
     * 机炮弹恒为 true（每发都亮）；普通爆弹按 1/4 概率（现实里曳光弹每 3~5 发夹一发）。
     */
    /**
     * 是否为本发弹丸挂曳光尾迹。
     *
     * <p><b>不能用构造期字段</b>：客户端实体是走空构造 {@code (World)} 由实体注册表反射创建的，
     * 不会执行服务端的 {@code (World, shooter, ...)} 构造，所以构造里设置的标志在客户端恒为 false
     * —— 这正是之前"tail 根本没挂载"的原因。</p>
     *
     * <p>改用双端一致的计算：实体 ID 在两端相同，取模结果一致，无需额外同步。</p>
     */
    protected boolean shouldAttachTracer() {
        // 0.93.1：**每一发都有曳光**（用户要求先全量，暂不做 3~4 发间隔）。
        // 若要恢复间隔，改回 `return (this.getEntityId() & 3) == 0;` 即可（双端一致）。
        return true;
    }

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
    /**
     * 0.94.2：爆弹**也能穿过树叶**，并像子弹一样击碎玻璃（都遵循科技枪安全模式）。
     *
     * <p>注意顺序：命中树叶时直接 return（不引爆、不播特效）；命中玻璃时先按安全模式决定
     * 是否击碎，然后照常引爆 —— 因为爆弹是爆炸弹药，玻璃后面应该吃到爆炸。</p>
     */
    @Override
    protected void onHit(RayTraceResult raytraceResultIn) {
        if (raytraceResultIn != null && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = raytraceResultIn.getBlockPos();
            IBlockState state = this.world.getBlockState(pos);
            if (com.teamytz.tgceaddon.entities.projectiles.BlockPenetration.isPenetrable(state)) {
                // 树叶/藤蔓/蛛网：直接穿过去（不引爆）
                return;
            }
            if (!this.world.isRemote && BlockPenetration.isGlass(state)
                    && BlockPenetration.canBreakBlocks(this.shooter)) {
                BlockPenetration.shatterGlass(this.world, pos);
            }
        }
        super.onHit(raytraceResultIn);
    }
    
    /** 曳光粒子系统是否已经附着过（每个弹丸只挂一次） */
    private boolean tracerAttached = false;

    /**
     * 曳光尾迹：**在客户端首帧把整个粒子系统附着到本实体上**，只调一次。
     *
     * <h3>为什么不能每 tick createFX</h3>
     * <p>Streak 的 ribbon 是靠<b>同一个粒子系统内</b>相邻粒子的 {@code prev/next} 链连起来的
     * （见 {@code TGParticleSystem} / {@code TGParticleStreak}）。
     * 之前每 tick 调一次 {@code TGFX.createFX(world, name, x,y,z)} 会新建一个**只含 1 个粒子**的系统，
     * 链永远连不起来 → 一个粒子都看不到。</p>
     *
     * <p>科技枪自己的火箭尾迹就是一次性附着：{@code RocketProjectile.createTrailFX()} 里
     * {@code ClientProxy.get().createFXOnEntity("RocketLauncherExhaust", this)}。
     * 附着后系统随实体移动，实体死亡（setDead）时系统一并消失。</p>
     */
    /** 对照组开关：为 true 时同时挂科技枪已验证的火箭尾迹，用于二分定位 */
    public static boolean TRACER_PROBE_TECHGUNS = false;   // 0.93.1：对照组已确认链路可用，关闭

    private void attachTracerTrail() {
        if (this.tracerAttached) {
            return;
        }
        this.tracerAttached = true;
        // 0.94.2：首帧在弹丸位置补一次枪口闪光（光强 15、时长统一 4 tick）。
        // 服务端无法生成该光源，只能由客户端在这里补，弹丸首帧位置≈炮口。
        com.teamytz.tgceaddon.entities.EntityMuzzleLight.spawnFlash(
                this.world, this.posX, this.posY, this.posZ, 15,
                com.teamytz.tgceaddon.client.fx.TracerHelper.FLASH_TICKS);
        try {
            // 探测：只创建不挂载，确认 FX 定义能否产出粒子系统
            java.util.List<techguns.client.particle.TGParticleSystem> probe =
                    techguns.client.particle.TGFX.createFXOnEntity(this, TRACER_FX);
            boolean registered = techguns.client.particle.TGFX.FXList.containsKey(TRACER_FX);
            com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                    "[曳光] attach: fx={} 已注册={} 探测系统数={}",
                    TRACER_FX, registered, probe == null ? -1 : probe.size());

            // 实际挂载
            com.teamytz.tgceaddon.client.fx.TracerHelper.attach(this, TRACER_FX);

            // 对照组：科技枪自己的火箭尾迹（确认调用路径本身是否有效）
            if (TRACER_PROBE_TECHGUNS) {
                java.util.List<techguns.client.particle.TGParticleSystem> ref =
                        techguns.client.particle.TGFX.createFXOnEntity(this, "RocketLauncherExhaust");
                com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                        "[曳光] 对照(科技枪火箭尾迹) 探测系统数={}", ref == null ? -1 : ref.size());
                techguns.client.ClientProxy.get().createFXOnEntity("RocketLauncherExhaust", this);
            }
        } catch (Throwable t) {
            com.teamytz.tgceaddon.TGCEAddon.getLogger().error("[曳光] 附着尾迹失败", t);
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        // 客户端首帧挂一次。判断走 shouldAttachTracer()（双端一致），不能用构造期字段
        if (this.world.isRemote && !this.isDead && this.shouldAttachTracer()) {
            this.attachTracerTrail();
            // 飞行光源：光照半径为火箭弹的一半，每 2 tick 一次（避免 LightPulse 泛滥）
            if ((this.ticksExisted & 1) == 0) {
                com.teamytz.tgceaddon.client.fx.TracerHelper.light(this.world, this.posX, this.posY, this.posZ);
            }
        }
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