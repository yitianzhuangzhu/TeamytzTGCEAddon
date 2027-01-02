package com.teamytz.tgceaddon.flight;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.api.flight.FlightResistanceApi;
import com.teamytz.tgceaddon.item.ItemElytraJetpack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import techguns.capabilities.TGExtendedPlayer;
import techguns.gui.player.TGPlayerInventory;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 飞行状态注册表（客户端/服务端共用；不引用任何客户端专用类）。
 *
 * <p>客户端保存完整物理状态；服务端保存由 {@code FlightSyncMessage} 上传的轻量状态
 * （phase/throttle/gliding/燃料累计），供温度、燃料、fallDistance、Mixin 判断使用。</p>
 */
public final class FlightManager {

    private static final Map<EntityPlayer, FlightState> CLIENT_STATES = new WeakHashMap<>();
    private static final Map<EntityPlayer, FlightState> SERVER_STATES = new WeakHashMap<>();
    private static final Map<EntityPlayer, Integer> CLIENT_FUEL = new WeakHashMap<>();

    private static Method setFlagMethod;

    private FlightManager() {
    }

    public static boolean isCustomEnabled() {
        return FlightConfig.customFlightEnabled;
    }

    public static ItemStack getBackpack(EntityPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        try {
            TGExtendedPlayer props = TGExtendedPlayer.get(player);
            if (props != null && props.tg_inventory != null && props.tg_inventory.inventory != null) {
                ItemStack back = props.tg_inventory.inventory.get(TGPlayerInventory.SLOT_BACK);
                if (back != null && !back.isEmpty() && back.getItem() instanceof ItemElytraJetpack) {
                    return back;
                }
            }
        } catch (Throwable ignored) {
        }
        return ItemStack.EMPTY;
    }

    public static boolean hasBackpack(EntityPlayer player) {
        return !getBackpack(player).isEmpty();
    }

    /**
     * 1.12.0：按玩家背部槽的喷气背包返回对应飞行参数（T1/T2/T3）。
     * 没有背包/旧状态时回退到 T3 参数。
     */
    public static FlightProfile getFlightProfile(EntityPlayer player) {
        ItemStack back = getBackpack(player);
        if (!back.isEmpty() && back.getItem() instanceof ItemElytraJetpack) {
            return ((ItemElytraJetpack) back.getItem()).getFlightProfile();
        }
        return FlightProfile.PLAYER_JETPACK;
    }

    // ===== 状态表 =====

    public static FlightState getClientState(EntityPlayer player) {
        return CLIENT_STATES.get(player);
    }

    public static FlightState getOrCreateClientState(EntityPlayer player) {
        FlightState s = CLIENT_STATES.get(player);
        if (s == null) {
            s = new FlightState();
            CLIENT_STATES.put(player, s);
        }
        return s;
    }

    public static void removeClientState(EntityPlayer player) {
        CLIENT_STATES.remove(player);
        CLIENT_FUEL.remove(player);
    }

    public static FlightState getServerState(EntityPlayer player) {
        return SERVER_STATES.get(player);
    }

    public static FlightState getOrCreateServerState(EntityPlayer player) {
        FlightState s = SERVER_STATES.get(player);
        if (s == null) {
            s = new FlightState();
            SERVER_STATES.put(player, s);
        }
        return s;
    }

    public static void removeServerState(EntityPlayer player) {
        SERVER_STATES.remove(player);
    }

    /** 当前某侧的有效状态：客户端世界读客户端表，服务端世界读服务端表 */
    private static FlightState stateFor(Entity entity) {
        if (!(entity instanceof EntityPlayer)) {
            return null;
        }
        EntityPlayer p = (EntityPlayer) entity;
        return p.world != null && p.world.isRemote ? CLIENT_STATES.get(p) : SERVER_STATES.get(p);
    }

    public static boolean isCustomFlying(Entity entity) {
        if (!FlightConfig.customFlightEnabled) {
            return false;
        }
        FlightState s = stateFor(entity);
        return s != null && s.phase.isCustomFlight();
    }

    /** Mixin：CUSTOM 飞行阶段取消原版 travel（完全由自定义物理接管） */
    public static boolean shouldCancelVanillaTravel(EntityLivingBase entity) {
        return isCustomFlying(entity);
    }

    /** Mixin：穿戴本背包时压制原版胸甲鞘翅 */
    public static boolean shouldSuppressVanillaElytra(EntityPlayer player) {
        return FlightConfig.customFlightEnabled && hasBackpack(player);
    }

    public static void clearElytraFlag(Entity entity) {
        if (entity == null) {
            return;
        }
        try {
            if (setFlagMethod == null) {
                setFlagMethod = Entity.class.getDeclaredMethod("func_70052_a", int.class, boolean.class);
                setFlagMethod.setAccessible(true);
            }
            setFlagMethod.invoke(entity, 7, false);
        } catch (Throwable ignored) {
        }
    }

    public static void setElytraFlag(Entity entity, boolean value) {
        if (entity == null) {
            return;
        }
        try {
            if (setFlagMethod == null) {
                setFlagMethod = Entity.class.getDeclaredMethod("func_70052_a", int.class, boolean.class);
                setFlagMethod.setAccessible(true);
            }
            setFlagMethod.invoke(entity, 7, value);
        } catch (Throwable ignored) {
        }
    }

    // ===== 燃料 =====

    public static int getClientFuelDamage(EntityPlayer player) {
        Integer v = CLIENT_FUEL.get(player);
        if (v != null) {
            return v;
        }
        ItemStack stack = getBackpack(player);
        return stack.isEmpty() ? 0 : stack.getItemDamage();
    }

    public static void setClientFuelDamage(EntityPlayer player, int damage) {
        if (player != null) {
            CLIENT_FUEL.put(player, damage);
        }
    }

    public static int getFuelMax(EntityPlayer player) {
        ItemStack stack = getBackpack(player);
        return stack.isEmpty() ? ItemElytraJetpack.FUEL_CAPACITY : stack.getMaxDamage();
    }

    public static boolean hasFuel(EntityPlayer player) {
        // 创造模式不消耗燃料（用户要求），燃料空了也能飞
        return player != null && (player.isCreative() || getClientFuelDamage(player) < getFuelMax(player));
    }

    // ===== 温度（供 TemperatureSystem） =====

    /**
     * 玩家当前飞行状态对应的温度（°C）；不在任何飞行/滑翔/喷气状态时返回 NaN。
     * CUSTOM = 200 + 300·throttle；普通喷气上升 = 400；潜行滑翔 = 200。
     */
    public static double getPlayerFlightTemperature(EntityPlayer player) {
        if (player == null) {
            return Double.NaN;
        }
        FlightState s = player.world != null && player.world.isRemote
                ? CLIENT_STATES.get(player) : SERVER_STATES.get(player);
        return temperatureOf(s);
    }

    public static double temperatureOf(FlightState s) {
        if (s == null) {
            return Double.NaN;
        }
        switch (s.phase) {
            case CUSTOM_POWERED:
                return 200.0D + 300.0D * FlightMath.clamp(s.throttle, 0.0D, 1.0D);
            case CUSTOM_GLIDE:
                return 200.0D;
            case JETPACK_ASCENT:
                return 400.0D;
            case OFF:
                return s.gliding ? 200.0D : Double.NaN;
            default:
                return Double.NaN;
        }
    }

    // ===== 服务端状态同步 =====

    public static void acceptClientState(EntityPlayer player, FlightPhase phase, double throttle, boolean gliding) {
        FlightState s = getOrCreateServerState(player);
        s.phase = phase == null ? FlightPhase.OFF : phase;
        s.throttle = FlightMath.clamp(throttle, 0.0D, 1.0D);
        s.gliding = gliding;
        s.lastUpdateTick = player.world.getTotalWorldTime();
        if (s.phase == FlightPhase.OFF && !s.gliding) {
            s.fuelAccum = 0.0D;
        }
    }

    // ===== G 生理 =====

    /**
     * 更新黑视/红视深度与 G-LOC 失控。
     * >8G / <-6G 是开始条件；深度按抗过载能力累积，回落时按恢复能力衰减。
     */
    public static void updateGPhysiology(FlightState s, EntityPlayer pilot, double dt) {
        if (s == null || pilot == null) {
            return;
        }
        double tolerance = FlightResistanceApi.tolerance(pilot, pilot);
        double recovery = FlightResistanceApi.recovery(pilot, pilot);
        double gz = s.lastGz;

        double overPos = Math.max(0.0D, gz - FlightConfig.G_BLACKOUT);
        double overNeg = Math.max(0.0D, FlightConfig.G_REDOUT - gz);

        if (overPos > 0.0D) {
            s.gPosDepth += overPos * (FlightConfig.G_DEPTH_PER_G_SECOND / tolerance) * dt;
        } else {
            s.gPosDepth -= FlightConfig.G_RECOVERY_BASE * recovery * dt;
        }
        if (overNeg > 0.0D) {
            s.gNegDepth += overNeg * (FlightConfig.G_DEPTH_PER_G_SECOND / tolerance) * dt;
        } else {
            s.gNegDepth -= FlightConfig.G_RECOVERY_BASE * recovery * dt;
        }
        s.gPosDepth = FlightMath.clamp(s.gPosDepth, 0.0D, 1.0D);
        s.gNegDepth = FlightMath.clamp(s.gNegDepth, 0.0D, 1.0D);

        if (s.gPosDepth >= 1.0D || s.gNegDepth >= 1.0D) {
            s.controlLocked = true;
        } else if (s.controlLocked
                && s.gPosDepth < FlightConfig.G_UNLOCK_DEPTH
                && s.gNegDepth < FlightConfig.G_UNLOCK_DEPTH) {
            s.controlLocked = false;
        }
    }

    /** 初始化客户端进入 CUSTOM 时的物理状态（从玩家当前 motion/rotation 接手）。 */
    public static void initClientStateForCustom(FlightState s, EntityPlayer player) {
        s.phase = FlightPhase.CUSTOM_POWERED;
        s.velocity = new Vec3d(player.motionX * 20.0D, player.motionY * 20.0D, player.motionZ * 20.0D);
        Vec3d[] basis = new Vec3d[3];
        FlightMath.basisFromYawPitch(player.rotationYaw, player.rotationPitch, basis);
        s.forward = basis[0];
        s.prevForward = s.forward;
        s.right = basis[1];
        s.up = basis[2];
        s.rollRate = 0.0D;
        s.pitchRate = 0.0D;
        s.yawRate = 0.0D;
        s.throttle = 0.0D;
        s.elevator = 0.0D;
        s.aileron = 0.0D;
        s.rudder = 0.0D;
        s.aimDir = basis[0];
        s.gPosDepth = 0.0D;
        s.gNegDepth = 0.0D;
        s.controlLocked = false;
        s.invertedMode = false;
        s.loopPull = false;
        s.lastGz = 1.0D;
        s.prevBankDeg = 0.0D;
        s.bankDeg = 0.0D;
        s.headingDeg = FlightMath.compassHeadingDegrees(s);
        s.prevHeadingDeg = s.headingDeg;
        s.gliding = false;
        s.fuelAccum = 0.0D;
        s.customTicks = 0;
    }

    /**
     * 退出 CUSTOM：把当前速度写回玩家 motion（格/tick），交回走路/原版物理。
     */
    public static void exitCustomToWalking(FlightState s, EntityPlayer player) {
        if (s != null && player != null) {
            // 1.07.0：CUSTOM 中 pitch 允许越过 ±90；退出走路前还原成原版等价视角
            normalizeLookToVanilla(player);
            Vec3d v = s.velocity;
            if (v != null) {
                player.motionX = v.x / 20.0D;
                player.motionY = v.y / 20.0D;
                player.motionZ = v.z / 20.0D;
            }
            if (player.onGround) {
                player.motionY = 0.0D;
            }
            s.phase = FlightPhase.OFF;
            s.velocity = new Vec3d(0.0D, 0.0D, 0.0D);
            s.throttle = 0.0D;
            s.elevator = 0.0D;
            s.aileron = 0.0D;
            s.rudder = 0.0D;
            s.rollRate = 0.0D;
            s.pitchRate = 0.0D;
            s.yawRate = 0.0D;
            s.gPosDepth = 0.0D;
            s.gNegDepth = 0.0D;
            s.controlLocked = false;
            s.invertedMode = false;
            s.gliding = false;
            s.lastGz = 1.0D;
            s.fuelAccum = 0.0D;
            s.prevBankDeg = 0.0D;
            s.bankDeg = 0.0D;
            player.fallDistance = 0.0F;
        }
    }

    /**
     * 把可能越过 ±90 的连续飞行视角还原成原版 [-90,90] 的等价 yaw/pitch（保持视线方向不变）。
     * 越顶视角（pitch < -90 或 > 90）会切换到 yaw+180、pitch 镜像的等价表示。
     */
    public static void normalizeLookToVanilla(EntityPlayer player) {
        Vec3d look = FlightMath.lookVec(player.rotationYaw, player.rotationPitch);
        double hLen = Math.sqrt(look.x * look.x + look.z * look.z);
        if (hLen > 1.0E-3D) {
            player.rotationYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        }
        player.rotationPitch = (float) Math.toDegrees(
                -Math.asin(FlightMath.clamp(look.y, -1.0D, 1.0D)));
        player.prevRotationYaw = player.rotationYaw;
        player.prevRotationPitch = player.rotationPitch;
    }
}
