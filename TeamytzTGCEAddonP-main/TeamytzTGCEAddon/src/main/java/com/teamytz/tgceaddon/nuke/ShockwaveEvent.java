package com.teamytz.tgceaddon.nuke;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

/**
 * 一次核爆的冲击波事件状态（docs/18）。
 *
 * <p>前沿半径 {@code r(t) = min(rShock, speed * (worldTime - startWorldTime))}；
 * 服务端每 tick 推进（{@link ShockwaveManager}），客户端用同一组参数本地模拟（{@code client.NukeClientState}），
 * 因此贴地粒子环与方块破坏天然同速。</p>
 *
 * <p>本类实装（阶段 3+4+5）：</p>
 * <ul>
 *   <li><b>冲击波破坏</b>（阶段 3）：环带 <code>(prevRadius, radius]</code> 内命中
 *       {@link NukeBlockRules#isShockwaveFragile}（植物类 + 玻璃）的方块逐层破坏；
 *       每 tick 受 {@code nukeShockMaxBlocksPerTick} 预算限制（超出进 pending 队列补做）；
 *       未加载区块默认跳过；安全模式（{@code blockDestructionAllowed == false}）不破坏、不点燃。</li>
 *   <li><b>点燃</b>（阶段 4）：环带内 {@code d ≤ R_ignite} 的可燃方块（{@link NukeBlockRules#isIgnitable}）
 *       按 {@code nukeIgniteChance} 概率在 {@code pos.up()} 放火（每 tick 上限 {@code nukeIgniteMaxPerTick}）；
 *       同 tick 先破坏后点燃（被破坏的方块不放火）。</li>
 *   <li><b>三区伤害</b>（阶段 5）：实体在波前经过（或首次进入）时结算一次；
 *       {@code d ≤ R_core} 由第一轮原版 Explosion 处理（这里跳过），
 *       {@code R_core < d ≤ R_ignite} 为点燃带（伤害/着火/击退），
 *       {@code R_ignite < d ≤ R_shock} 为冲击带（伤害/击退）；
 *       伤害源为原版 {@code DamageSource.causeExplosionDamage(coreExplosion)}（用户定：死亡表现沿用原版）。</li>
 * </ul>
 */
public class ShockwaveEvent {

    /** 待处理方块上限告警阈值 */
    private static final int BACKLOG_WARN_SIZE = 20000;

    public final int eventId;
    public final double x;
    public final double y;
    public final double z;
    public final double rCore;
    public final double rIgnite;
    public final double rShock;
    public final double speed;
    /** 安全模式等为 false 时：冲击波与点燃都不破坏（伤害仍结算） */
    public final boolean blockDestructionAllowed;
    /** 第一轮原版 Explosion（供冲击波破坏方块、点燃、伤害源复用） */
    public final Explosion coreExplosion;
    /** 创建时的 world.getTotalWorldTime() */
    public final long startWorldTime;
    /** 射手 / 投射物实体 id（-1 = 无），用于伤害排除 */
    public final int shooterId;
    public final int projectileId;

    /** 上一 tick 的波前半径 / 当前波前半径 */
    public double prevRadius = 0.0D;
    public double radius = 0.0D;

    public boolean finished = false;

    /** 已经吃过点燃带/冲击带伤害的实体 id（防重复） */
    public final Set<Integer> damagedEntities = new HashSet<>();
    /** 已经被冲击波击退过的生物 id（防重复；1.22.0 与伤害解耦） */
    public final Set<Integer> pushedEntities = new HashSet<>();

    /** 超过每 tick 预算的脆弱方块（坐标），后续 tick 补做 */
    private final Deque<BlockPos> pending = new ArrayDeque<>();

    /** 本事件累计破坏方块数 / 累计点燃数（调试/日志用） */
    public int totalDestroyed = 0;
    public int totalIgnited = 0;
    private boolean backlogWarned = false;

    // 每 tick 统计（服务端单线程，字段足够）
    private int igniteLeftThisTick = 0;
    private int ignitedThisTick = 0;
    private int damagedThisTick = 0;

    public ShockwaveEvent(int eventId, World world, double x, double y, double z,
                          double rCore, double rIgnite, double rShock, double speed,
                          boolean blockDestructionAllowed, Explosion coreExplosion,
                          int shooterId, int projectileId) {
        this.eventId = eventId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.rCore = rCore;
        this.rIgnite = rIgnite;
        this.rShock = rShock;
        this.speed = Math.max(0.05D, speed);
        this.blockDestructionAllowed = blockDestructionAllowed;
        this.coreExplosion = coreExplosion;
        this.startWorldTime = world.getTotalWorldTime();
        this.shooterId = shooterId;
        this.projectileId = projectileId;
    }

    /**
     * 推进本 tick：更新 prevRadius/radius，并处理本 tick 环带（破坏 → 点燃 → 实体伤害）。
     *
     * @return true 表示本事件已结束（应移除）
     */
    public boolean advance(World world) {
        if (finished) {
            return true;
        }
        long elapsed = world.getTotalWorldTime() - startWorldTime;
        if (elapsed < 0L) {
            elapsed = 0L;
        }
        prevRadius = radius;
        radius = Math.min(rShock, speed * (double) elapsed);

        try {
            processRing(world);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[核弹] 事件 #{} 环带处理异常，结束该事件", eventId, t);
            finished = true;
            return true;
        }
        if (radius >= rShock) {
            finished = true;
            // 1.28.0：冲击波结束（脆弱方块已清除、点燃已完成）后，开始按燃烧半径把地表替换为对应烧焦方块
            if (blockDestructionAllowed && ConfigHandler.nukeCharredReplacementEnabled) {
                NukeCharredManager.schedule(world, x, y, z, rCore, rIgnite);
            }
            return true;
        }
        return false;
    }

    // ===== 每 tick 环带处理 =====

    private void processRing(World world) {
        int budget = Math.max(16, ConfigHandler.nukeShockMaxBlocksPerTick);
        int destroyedThisTick = 0;
        igniteLeftThisTick = Math.max(0, ConfigHandler.nukeIgniteMaxPerTick);
        ignitedThisTick = 0;
        damagedThisTick = 0;

        // 1) 先补做前几 tick 积压的破坏
        if (blockDestructionAllowed) {
            while (destroyedThisTick < budget && !pending.isEmpty()) {
                BlockPos p = pending.poll();
                if (tryDestroy(world, p)) {
                    destroyedThisTick++;
                    totalDestroyed++;
                }
            }
        } else if (!pending.isEmpty()) {
            pending.clear();
        }

        // 2) 扫描本 tick 新环带 (prevRadius, radius]：破坏 + 点燃
        int scanMs = 0;
        if (blockDestructionAllowed && radius > prevRadius) {
            long t0 = System.nanoTime();
            destroyedThisTick += scanRing(world, budget - destroyedThisTick);
            scanMs = (int) ((System.nanoTime() - t0) / 1000000L);
        }

        // 3) 三区伤害（安全模式不阻止伤害；只处理 R_core 之外的点燃带/冲击带）
        if (radius > rCore && radius > prevRadius) {
            // 1.22.0：冲击波范围内的生物先击退（与伤害解耦，即使被伤害打死也有明显击退）
            applyShockwaveKnockback(world);
            // 1.22.1：点燃带/冲击带伤害同样标记为核弹伤害（DynamicStealth 刺杀/潜行攻击联动不生效）
            NukeDamageContext.enter();
            try {
                applyZoneDamage(world);
            } finally {
                NukeDamageContext.leave();
            }
        }

        if (pending.size() > BACKLOG_WARN_SIZE && !backlogWarned) {
            backlogWarned = true;
            TGCEAddon.getLogger().warn("[核弹] 事件 #{} 冲击波积压待处理方块 {}（超过 {}），破坏会滞后于波前",
                    eventId, pending.size(), BACKLOG_WARN_SIZE);
        }
        if (ConfigHandler.nukeDebug && (destroyedThisTick > 0 || ignitedThisTick > 0
                || damagedThisTick > 0 || radius > prevRadius)) {
            TGCEAddon.getLogger().info("[核弹] #{} r={} (prev={}) destroyed={} ignited={} damage={} pending={} total={} scan={}ms",
                    eventId, fmt(radius), fmt(prevRadius), destroyedThisTick, ignitedThisTick,
                    damagedThisTick, pending.size(), totalDestroyed, scanMs);
        }
    }

    /**
     * 扫描环带 (prevRadius, radius]：按「球面壳层」枚举，跳过球外/球内、空气列（高于 heightmap 的 y）。
     *
     * @param budgetLeft 本 tick 还能直接破坏多少个
     * @return 本函数直接破坏的方块数
     */
    private int scanRing(World world, int budgetLeft) {
        int destroyed = 0;
        double r1 = radius;
        double r0 = Math.max(0.0D, prevRadius);
        if (r1 <= r0) {
            return 0;
        }
        double r1sq = r1 * r1;
        double r0sq = r0 * r0;
        int minBX = (int) Math.ceil(x - r1 - 0.5D);
        int maxBX = (int) Math.floor(x + r1 - 0.5D);
        int minBZ = (int) Math.ceil(z - r1 - 0.5D);
        int maxBZ = (int) Math.floor(z + r1 - 0.5D);
        int worldHeight = world.getHeight();
        boolean allowUnloaded = ConfigHandler.nukeShockAffectUnloadedChunks;
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

        for (int bx = minBX; bx <= maxBX; bx++) {
            double dx = bx + 0.5D - x;
            double dx2 = dx * dx;
            if (dx2 > r1sq) {
                continue;
            }
            for (int bz = minBZ; bz <= maxBZ; bz++) {
                double dz = bz + 0.5D - z;
                double rh2 = dx2 + dz * dz;
                if (rh2 > r1sq) {
                    continue;
                }
                mpos.setPos(bx, 0, bz);
                if (!allowUnloaded && !world.isBlockLoaded(mpos)) {
                    continue;
                }
                int top = world.getHeight(bx, bz);
                double outer = Math.sqrt(r1sq - rh2);
                if (rh2 >= r0sq) {
                    // 整根竖轴都落在外壳内：dy ∈ (-outer, outer]
                    int yMin = (int) Math.floor(y - outer - 0.5D) + 1;
                    int yMax = (int) Math.floor(y + outer - 0.5D);
                    destroyed += scanColumn(world, mpos, dx2, rh2, bx, bz, yMin, yMax, top, worldHeight,
                            budgetLeft - destroyed);
                } else {
                    double inner = Math.sqrt(r0sq - rh2);
                    // 上半：dy ∈ (inner, outer]
                    int yMinTop = (int) Math.floor(y + inner - 0.5D) + 1;
                    int yMaxTop = (int) Math.floor(y + outer - 0.5D);
                    destroyed += scanColumn(world, mpos, dx2, rh2, bx, bz, yMinTop, yMaxTop, top, worldHeight,
                            budgetLeft - destroyed);
                    // 下半：dy ∈ [-outer, -inner)
                    int yMinBot = (int) Math.ceil(y - outer - 0.5D);
                    int yMaxBot = (int) Math.ceil(y - inner - 0.5D) - 1;
                    destroyed += scanColumn(world, mpos, dx2, rh2, bx, bz, yMinBot, yMaxBot, top, worldHeight,
                            budgetLeft - destroyed);
                }
            }
        }
        return destroyed;
    }

    private int scanColumn(World world, BlockPos.MutableBlockPos mpos, double dx2, double rh2,
                           int bx, int bz, int yMin, int yMax, int top, int worldHeight, int budgetLeft) {
        if (yMin > yMax || yMax < 0 || yMin >= worldHeight) {
            return 0;
        }
        int lo = Math.max(0, yMin);
        int hi = Math.min(yMax, Math.min(top, worldHeight - 1));
        if (lo > hi) {
            return 0;
        }
        double igniteSq = rIgnite * rIgnite;
        int destroyed = 0;
        for (int by = lo; by <= hi; by++) {
            mpos.setPos(bx, by, bz);
            IBlockState state = world.getBlockState(mpos);
            if (state.getMaterial() == Material.AIR) {
                continue;
            }
            // 方块中心到爆心的距离平方（用于点燃带判定）
            double dy = (by + 0.5D) - y;
            double d2 = rh2 + dy * dy;
            boolean fragile = NukeBlockRules.isShockwaveFragile(world, mpos, state);
            if (fragile) {
                if (destroyed < budgetLeft) {
                    if (tryDestroy(world, mpos)) {
                        destroyed++;
                        totalDestroyed++;
                    }
                } else {
                    pending.add(new BlockPos(bx, by, bz));
                }
                continue; // 被破坏的方块不再点燃
            }
            // 点燃：d ≤ R_ignite 的可燃方块（同 tick 先破坏后点燃）
            if (d2 <= igniteSq && igniteLeftThisTick > 0 && NukeBlockRules.isIgnitable(world, mpos, state)) {
                if (tryIgnite(world, mpos)) {
                    igniteLeftThisTick--;
                    ignitedThisTick++;
                    totalIgnited++;
                }
            }
        }
        return destroyed;
    }

    /** 真正破坏一个方块（再次确认仍是脆弱方块，避免破坏已被其它途径改变的方块）。 */
    private boolean tryDestroy(World world, BlockPos pos) {
        if (!ConfigHandler.nukeShockAffectUnloadedChunks && !world.isBlockLoaded(pos)) {
            return false;
        }
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == Material.AIR) {
            return false;
        }
        if (!NukeBlockRules.isShockwaveFragile(world, pos, state)) {
            return false;
        }
        // 破坏碎屑粒子（阶段 6，服务端广播给附近玩家；概率 nukeShockDustChance）
        if (ConfigHandler.nukeShockDustChance > 0.0F && world instanceof net.minecraft.world.WorldServer
                && world.rand.nextFloat() < ConfigHandler.nukeShockDustChance) {
            try {
                ((net.minecraft.world.WorldServer) world).spawnParticle(
                        net.minecraft.util.EnumParticleTypes.BLOCK_CRACK,
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        2, 0.2D, 0.2D, 0.2D, 0.0D,
                        net.minecraft.block.Block.getStateId(state));
            } catch (Throwable ignored) {
            }
        }
        state.getBlock().onBlockExploded(world, pos, coreExplosion);
        return true;
    }

    /** 在可燃方块上方放火（概率 nukeIgniteChance；上方必须是空气）。 */
    private boolean tryIgnite(World world, BlockPos pos) {
        float chance = ConfigHandler.nukeIgniteChance;
        if (chance <= 0.0F || world.rand.nextFloat() >= chance) {
            return false;
        }
        BlockPos up = pos.up();
        if (up.getY() < 0 || up.getY() >= world.getHeight()) {
            return false;
        }
        if (!world.isAirBlock(up)) {
            return false;
        }
        world.setBlockState(up, Blocks.FIRE.getDefaultState(), 3);
        return true;
    }

    // ===== 三区伤害（阶段 5）=====

    private void applyZoneDamage(World world) {
        double r = radius;
        AxisAlignedBB aabb = new AxisAlignedBB(x - r, y - r, z - r, x + r, y + r, z + r);
        List<Entity> list = world.getEntitiesWithinAABB(Entity.class, aabb);
        if (list.isEmpty()) {
            return;
        }
        float igniteDmg = ConfigHandler.nukeDamageIgniteZone;
        float shockDmg = ConfigHandler.nukeDamageShockZone;
        float kbIgnite = ConfigHandler.nukeKnockbackIgniteZone;
        float kbShock = ConfigHandler.nukeKnockbackShockZone;
        int burnTicks = ConfigHandler.nukeBurnTicksIgniteZone;
        boolean los = ConfigHandler.nukeLosAttenuation;
        float losMin = ConfigHandler.nukeLosMinFactor;
        boolean damageOwner = ConfigHandler.nukeDamageOwner;
        Vec3d eyeCenter = new Vec3d(x, y, z);

        for (Entity e : list) {
            if (e == null || e.isDead || e.isImmuneToExplosions()) {
                continue;
            }
            if (!e.canBeCollidedWith()) {
                continue;
            }
            int id = e.getEntityId();
            if (id == this.projectileId || (!damageOwner && id == this.shooterId)) {
                continue;
            }
            if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) {
                continue;
            }
            if (damagedEntities.contains(id)) {
                continue;
            }
            double ex = e.posX;
            double ey = e.posY + (double) e.height * 0.5D;
            double ez = e.posZ;
            double ddx = ex - x;
            double ddy = ey - y;
            double ddz = ez - z;
            double d = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            if (d <= rCore || d > r || d > rShock) {
                continue; // 爆心区由原版 Explosion 处理；本 tick 波前还没到的不处理
            }
            boolean inIgniteZone = d <= rIgnite;
            float amount = inIgniteZone ? igniteDmg : shockDmg;
            if (amount <= 0.0F && !inIgniteZone) {
                damagedEntities.add(id);
                continue;
            }
            if (los && amount > 0.0F) {
                float density = world.getBlockDensity(eyeCenter, e.getEntityBoundingBox());
                amount *= Math.max(losMin, density);
            }
            if (amount > 0.0F) {
                e.attackEntityFrom(DamageSource.causeExplosionDamage(coreExplosion), amount);
            }
            if (inIgniteZone && burnTicks > 0 && e instanceof EntityLivingBase) {
                ((EntityLivingBase) e).setFire(burnTicks);
            }
            damagedEntities.add(id);
            damagedThisTick++;
        }
    }

    // ===== 1.22.0：冲击波击退（只对生物 EntityLivingBase） =====

    /**
     * 波前经过时把 R_shock 内（R_core 之外，爆心内的生物已由原版 Explosion 击退）的生物向外掀飞：
     * 水平向外 + 上抛分量，写入 motion 并置 {@code velocityChanged = true}（让客户端收到速度包，击退可见）。
     * 与伤害互不依赖：即使随后被点燃带/冲击带伤害打死也会被甩出去。
     * 每人（实体 id）只击退一次；排除投射物、射手（damageOwner=false 时）、旁观者。
     */
    private void applyShockwaveKnockback(World world) {
        double r = radius;
        AxisAlignedBB aabb = new AxisAlignedBB(x - r, y - r, z - r, x + r, y + r, z + r);
        List<EntityLivingBase> list = world.getEntitiesWithinAABB(EntityLivingBase.class, aabb);
        if (list.isEmpty()) {
            return;
        }
        float kbIgnite = ConfigHandler.nukeKnockbackIgniteZone;
        float kbShock = ConfigHandler.nukeKnockbackShockZone;
        boolean damageOwner = ConfigHandler.nukeDamageOwner;
        for (EntityLivingBase e : list) {
            if (e == null || e.isDead) {
                continue;
            }
            int id = e.getEntityId();
            if (pushedEntities.contains(id)) {
                continue;
            }
            if (!damageOwner && id == this.shooterId) {
                continue;
            }
            if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) {
                continue;
            }
            double ex = e.posX;
            double ey = e.posY + (double) e.height * 0.5D;
            double ez = e.posZ;
            double ddx = ex - x;
            double ddy = ey - y;
            double ddz = ez - z;
            double d = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            if (d <= rCore || d > r || d > rShock) {
                continue; // 爆心内由原版 Explosion 击退；波前还没到的等下一 tick
            }
            double kb = (d <= rIgnite) ? kbIgnite : kbShock;
            if (kb <= 0.0D) {
                pushedEntities.add(id);
                continue;
            }
            if (e instanceof EntityLivingBase) {
                kb = EnchantmentProtection.getBlastDamageReduction(e, kb);
            }
            double hl = Math.sqrt(ddx * ddx + ddz * ddz);
            double hx;
            double hz;
            if (hl > 1.0E-4D) {
                hx = ddx / hl;
                hz = ddz / hl;
            } else {
                hx = 0.0D;
                hz = 0.0D;
            }
            e.motionX += hx * kb;
            e.motionZ += hz * kb;
            // 上抛：保证被掀离地面（与 kb 成正比，至少 0.22 格/tick）
            e.motionY += Math.max(0.22D, kb * 0.35D);
            e.velocityChanged = true; // 关键：让客户端收到速度包，击退才会显示出来
            pushedEntities.add(id);
        }
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
