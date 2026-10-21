package com.teamytz.tgceaddon.entities;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;

/**
 * 光束「烧穿方块」的进度账本（服务端）。
 *
 * <p>为什么不用原版工具那套：{@code getDestroySpeed / canHarvestBlock} 只决定「按住左键时原版裂纹
 * 涨多快」，观感和节奏都被原版公式锁死。这里走的是另一条路——光束每次命中给目标方块累积一个点数，
 * 攒够 {@code 硬度 × 30} 就把方块打碎，速度完全由档位的 {@code burnPower} 控制。</p>
 *
 * <p>数值模型：{@code needed = max(1, 硬度 × 30)}（≈ 原版手挖所需的 tick 数）。
 * 例：泥土 0.5 → 15 点；石头 1.5 → 45 点；黑曜石 50 → 1500 点。
 * 每 tick 每条光束贡献一次 {@code burnPower}（NDR 式光束是「每 tick 重新对准射手」的实体，
 * 射速 5 tick + 寿命 10 tick ⇒ 同一方块通常有 2 条光束在照，实际速度约为 2 × burnPower / tick）。</p>
 *
 * <p>进度按「射手」记账（{@link WeakHashMap}，玩家退出即自动回收），
 * 换目标或 8 tick 没再照到就清空并撤掉裂纹显示。</p>
 */
public final class BeamBurnTracker {

    /** 多久没再照到同一方块就判定为「松开/移开准星」（tick）。 */
    private static final int TARGET_TIMEOUT = 8;

    /** 每 tick 有多少次「原版手挖 tick」被折算。硬度 × 30 = 手挖所需 tick 数。 */
    private static final float HARDNESS_TICKS = 30.0f;

    private static final Map<EntityPlayer, Burn> BURNS = new WeakHashMap<>();

    private BeamBurnTracker() {
    }

    private static final class Burn {
        BlockPos pos;
        int dim;
        int lastTick;
        float progress;
        float needed;
        Block block;
    }

    /**
     * 光束命中一个方块（每 tick 调用一次，服务端）。
     *
     * @param hardness    {@code state.getBlockHardness(world, pos)}，调用方已保证 >= 0
     * @param burnPower   本次命中贡献的点数
     * @param dropBlocks  打碎后是否掉落
     */
    public static void hit(World world, EntityPlayer player, BlockPos pos, IBlockState state,
                           float hardness, float burnPower, boolean dropBlocks) {
        if (world.isRemote || !(player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) player;
        int now = mp.ticksExisted;

        Burn burn = BURNS.get(mp);
        if (burn == null) {
            burn = new Burn();
            BURNS.put(mp, burn);
        }

        boolean retarget = burn.pos == null
                || !burn.pos.equals(pos)
                || burn.dim != world.provider.getDimension()
                || burn.block != state.getBlock()
                || now - burn.lastTick > TARGET_TIMEOUT;
        if (retarget) {
            clearOverlay(mp, world, burn);
            burn.pos = pos.toImmutable();
            burn.dim = world.provider.getDimension();
            burn.block = state.getBlock();
            burn.progress = 0.0f;
            burn.needed = Math.max(1.0f, hardness * HARDNESS_TICKS);
        }
        burn.lastTick = now;
        burn.progress += burnPower;

        if (burn.progress >= burn.needed) {
            breakBlock(world, mp, pos, state, dropBlocks);
            clearOverlay(mp, world, burn);
            burn.pos = null;
            BURNS.remove(mp);
            return;
        }

        int stage = (int) Math.min(9.0f, burn.progress / burn.needed * 10.0f);
        world.sendBlockBreakProgress(mp.getEntityId(), pos, stage);
    }

    /** 主动清空某个射手的进度（换枪/放下枪时可选调用）。 */
    public static void clear(EntityPlayer player, World world) {
        Burn burn = BURNS.remove(player);
        if (burn != null && player instanceof EntityPlayerMP) {
            clearOverlay((EntityPlayerMP) player, world, burn);
        }
    }

    private static void clearOverlay(EntityPlayerMP player, World world, Burn burn) {
        if (burn.pos != null) {
            world.sendBlockBreakProgress(player.getEntityId(), burn.pos, -1);
        }
        burn.progress = 0.0f;
    }

    /**
     * 打碎方块：整套走「像玩家挖掉的一样」的流程。
     *
     * <p>顺序照抄科技枪已经跑通的 {@code GenericGunMeleeCharge.onBlockStartBreak}，
     * 这样领地插件（{@code ForgeHooks.onBlockBreakEvent} 返回 -1）、掉落、经验、
     * 方块碎裂粒子与客户端同步全部正确。</p>
     */
    private static void breakBlock(World world, EntityPlayerMP player, BlockPos pos, IBlockState state,
                                   boolean dropBlocks) {
        int xp = ForgeHooks.onBlockBreakEvent(world, player.interactionManager.getGameType(), player, pos);
        if (xp < 0) {
            return;   // 被保护插件拒绝
        }
        Block block = state.getBlock();
        block.onBlockHarvested(world, pos, state, player);
        TileEntity tile = world.getTileEntity(pos);
        if (block.removedByPlayer(state, world, pos, player, true)) {
            block.onBlockDestroyedByPlayer(world, pos, state);   // 注意映射名是 onBlockDestroyedByPlayer，不是 onPlayerDestroy
            if (dropBlocks && !player.capabilities.isCreativeMode) {
                block.harvestBlock(world, player, pos, state, tile, player.getHeldItemMainhand());
                block.dropXpOnBlockBreak(world, pos, xp);
            }
            world.playEvent(2001, pos, Block.getStateId(state));   // 碎裂粒子
            player.connection.sendPacket(new SPacketBlockChange(world, pos));
        }
    }
}
