package com.teamytz.tgceaddon.flight.client;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.flight.FlightConfig;
import com.teamytz.tgceaddon.flight.FlightController;
import com.teamytz.tgceaddon.flight.FlightInput;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightPhysics;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.network.FlightSyncMessage;
import com.teamytz.tgceaddon.network.PacketHandler;
import com.teamytz.tgceaddon.proxy.ClientProxy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.TGSounds;
import techguns.client.audio.TGSound;
import techguns.client.audio.TGSoundCategory;

/**
 * 客户端玩家背包 Host 的 Phase 1 主循环：
 * 输入（F 切换 / WASD 手动杆 / Shift-Z 油门 / 自由观察 / 空格普通喷气 / 潜行滑翔）、
 * 状态机、自定义物理与飞控、G 生理、状态同步。
 */
@SideOnly(Side.CLIENT)
public class ClientFlightHandler {

    private static final int FREE_LOOK_RETURN_TICKS = 6;
    /** 喷气音效音量（1.08.1：0.75 → 1.2，和普通喷气上升同一响度档位） */
    private static final float JETPACK_SOUND_VOLUME = 1.2F;

    private FlightPhase lastSentPhase;
    private boolean lastSentGliding;
    private double lastSentThrottle = -1.0D;
    private long lastSyncTime = -100L;
    private boolean wasActive;
    private boolean loggedOnce;
    /** 本 tick 自定义物理移动前的位置：tickEnd 写回 prevPos，让渲染在 tick 间插值（否则相机位置 20Hz 抖动） */
    private boolean flightMovedThisTick;
    private double flightPrevX;
    private double flightPrevY;
    private double flightPrevZ;
    // 1.08.0：自研飞行背包的喷气音效（沿用科技枪 jetpack 音效资源）
    private TGSound jetpackLoopSound;
    private boolean jetpackSoundActive;
    private EntityPlayer jetpackSoundPlayer;

    // ===== 键位回调（ClientProxy.onKeyInput 调用） =====

    public static void onActivationKey() {
        if (!FlightConfig.customFlightEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        EntityPlayer player = mc.player;
        FlightState state = FlightManager.getOrCreateClientState(player);
        if (state.phase.isCustomFlight()) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] F 退出 CUSTOM phase={}", state.phase);
            }
            exitCustom(player, state);
            return;
        }
        if (player.onGround || player.capabilities.isFlying || player.isRiding()
                || player.isInWater() || player.isInLava()) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] F 无法进入: onGround={} flying={} riding={} water={} lava={}",
                        player.onGround, player.capabilities.isFlying, player.isRiding(),
                        player.isInWater(), player.isInLava());
            }
            return;
        }
        if (!FlightManager.hasBackpack(player) || !FlightManager.hasFuel(player)) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] F 无法进入: backpack={} hasFuel={}",
                        FlightManager.hasBackpack(player), FlightManager.hasFuel(player));
            }
            return;
        }
        FlightManager.initClientStateForCustom(state, player);
        state.dimension = player.dimension;
        // 用户要求：进入飞行时默认油门 50%
        state.throttle = 0.5D;
        state.aimDir = FlightMath.lookVec(player.rotationYaw, player.rotationPitch);
        state.freeLook = false;
        state.returningFromFreeLook = false;
        state.returnTicks = 0;
        ItemStack back = FlightManager.getBackpack(player);
        if (!back.isEmpty()) {
            FlightManager.setClientFuelDamage(player, back.getItemDamage());
        }
        player.fallDistance = 0.0F;
        if (FlightConfig.DEBUG_LOG) {
            TGCEAddon.getLogger().info("[Flight] CLIENT 进入 CUSTOM：throttle=0.5 onGround={} vel=({},{},{}) pos=({},{},{})",
                    player.onGround, state.velocity.x, state.velocity.y, state.velocity.z,
                    player.posX, player.posY, player.posZ);
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (player == null || player.world == null || !player.world.isRemote) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (player != mc.player) {
            return;
        }
        FlightState state = FlightManager.getOrCreateClientState(player);
        // 1.13.6：第三人称下视角越顶必须在相机渲染前归一化（不再只限 CUSTOM 阶段）；
        // 否则原版第三人称相机 cos(pitch) 变负，会把相机放到玩家前方，玩家和前方导弹被裁剪掉。
        normalizeThirdPersonLook(player, state);
        if (event.phase == TickEvent.Phase.END) {
            tickEnd(player, state);
            return;
        }
        tickStart(player, state, mc);
    }

    private void tickStart(EntityPlayer player, FlightState state, Minecraft mc) {
        if (!FlightConfig.customFlightEnabled) {
            if (state.phase != FlightPhase.OFF || state.gliding || state.isCustomFlight()) {
                state.resetOff();
                state.dimension = Integer.MIN_VALUE;
                syncState(player, state, true);
            }
            return;
        }

        boolean hasPack = FlightManager.hasBackpack(player);

        // ===== 强制退出条件 =====
        if (state.phase.isCustomFlight()) {
            if (!hasPack || player.isDead || player.dimension != state.dimension
                    || player.capabilities.isFlying || player.isRiding()
                    || player.isInWater() || player.isInLava()) {
                if (FlightConfig.DEBUG_LOG) {
                    TGCEAddon.getLogger().info("[Flight] 强制退出 CUSTOM: hasPack={} dead={} dim={}/{} flying={} riding={} water={} lava={}",
                            hasPack, player.isDead, player.dimension, state.dimension,
                            player.capabilities.isFlying, player.isRiding(), player.isInWater(), player.isInLava());
                }
                exitCustom(player, state);
                // 退出后本 tick 继续走非 CUSTOM 分支（可能按住空格开始喷气上升）
            }
        }
        if (!hasPack && state.phase != FlightPhase.OFF) {
            state.phase = FlightPhase.OFF;
        }

        if (state.phase.isCustomFlight()) {
            updateFreeLook(player, state, mc, true);
            tickCustom(player, state, mc);
        } else {
            tickNonCustom(player, state, mc, hasPack);
        }
        syncState(player, state, false);
    }

    private void tickEnd(EntityPlayer player, FlightState state) {
        // 1.10.2 / 1.13.6：第一人称允许 pitch 越过 ±90；第三人称下归一化成原版等价视角。
        normalizeThirdPersonLook(player, state);
        // 1.06.2：自定义物理在 PlayerTickEvent.START 移动了玩家，随后 Entity.onEntityUpdate 会把
        // prevPos 设成移动后的 pos，导致相机/实体渲染没有 tick 间位置插值 → 画面抖动。
        // 这里恢复为本 tick 移动前的位置，渲染即可用 prevPos→pos + partialTicks 平滑插值。
        if (flightMovedThisTick) {
            player.prevPosX = flightPrevX;
            player.prevPosY = flightPrevY;
            player.prevPosZ = flightPrevZ;
            flightMovedThisTick = false;
        }
        // CUSTOM 中 Shift 是油门（油门增加），不是原版潜行：
        // PlayerTickEvent.END 在 onLivingUpdate/travel 之后、onUpdateWalkingPlayer 发送 CPacketInput 之前，
        // 这里清掉 movementInput.sneak，客户端就不会发潜行包、也不会蹲下/降低眼高。
        if (state.phase.isCustomFlight() && player instanceof EntityPlayerSP) {
            EntityPlayerSP sp = (EntityPlayerSP) player;
            if (sp.movementInput != null) {
                sp.movementInput.sneak = false;
            }
        }
        // 自由观察松开后的相机回正：在 tick 末尾再压一次朝向，防止鼠标在 onLivingUpdate 中把它拉走
        if (state.phase.isCustomFlight() && state.returningFromFreeLook) {
            applyReturnPose(player, state);
        }
        // 保证渲染阶段（原版鞘翅姿态用 motion 判定机体朝向）拿到的是真实飞行速度
        if (state.phase.isCustomFlight()) {
            player.motionX = state.velocity.x / 20.0D;
            player.motionY = state.velocity.y / 20.0D;
            player.motionZ = state.velocity.z / 20.0D;
        }
        updateJetpackSound(player, state, Minecraft.getMinecraft());
    }

    /**
     * 1.08.0：CUSTOM_POWERED（throttle>0）与非 CUSTOM 普通喷气上升时播放科技枪 jetpack 循环音效；
     * 滑翔/油门 0/退出时停止并播放结束音。之前新飞行机制没有任何引擎声。
     */
    private void updateJetpackSound(EntityPlayer player, FlightState state, Minecraft mc) {
        if (mc == null || mc.player == null) {
            return;
        }
        if (jetpackSoundPlayer != player) {
            // 切换世界/重新进入时旧 Sound 已随世界清掉，重置本地状态避免不响
            jetpackSoundPlayer = player;
            jetpackLoopSound = null;
            jetpackSoundActive = false;
        }
        boolean thrusting = state.phase == FlightPhase.JETPACK_ASCENT
                || (state.phase == FlightPhase.CUSTOM_POWERED && state.throttle > 0.001D);
        if (thrusting) {
            if (!jetpackSoundActive) {
                playFlightSound(mc, player, TGSounds.JETPACK_START, 1.0F, false, false);
                TGSound loop = new TGSound(TGSounds.JETPACK_LOOP, player, JETPACK_SOUND_VOLUME, 1.0F,
                        true, true, false, TGSoundCategory.PLAYER_EFFECT);
                mc.getSoundHandler().playSound(loop);
                jetpackLoopSound = loop;
                jetpackSoundActive = true;
            }
            if (jetpackLoopSound != null) {
                // 普通上升用 1.0 的基准音高；CUSTOM 随油门从 0.9 平滑升到 1.2
                if (state.phase == FlightPhase.CUSTOM_POWERED) {
                    jetpackLoopSound.setPitch(0.9F + 0.3F * (float) state.throttle);
                } else {
                    jetpackLoopSound.setPitch(1.0F);
                }
            }
        } else if (jetpackSoundActive) {
            if (jetpackLoopSound != null) {
                jetpackLoopSound.setDonePlaying();
                jetpackLoopSound = null;
            }
            playFlightSound(mc, player, TGSounds.JETPACK_END, 1.0F, false, false);
            jetpackSoundActive = false;
        }
    }

    private static void playFlightSound(Minecraft mc, EntityPlayer player, SoundEvent event,
                                        float pitch, boolean repeat, boolean moving) {
        TGSound sound = new TGSound(event, player, JETPACK_SOUND_VOLUME, pitch, repeat, moving, false,
                TGSoundCategory.PLAYER_EFFECT);
        mc.getSoundHandler().playSound(sound);
    }

    /**
     * 1.06.0：第一人称相机随飞行滚转倾斜（bank 右倾为正 → CameraSetup.roll 正）。
     * 视角 yaw/pitch 仍由鼠标控制；这里只叠加机体滚转。
     */
    @SubscribeEvent
    public void onCameraSetup(net.minecraftforge.client.event.EntityViewRenderEvent.CameraSetup event) {
        if (!FlightConfig.customFlightEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || event.getEntity() != mc.player) {
            return;
        }
        if (mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        FlightState state = FlightManager.getClientState(mc.player);
        if (state == null || !state.phase.isCustomFlight()) {
            return;
        }
        // 1.07.3：自由观察时就是一个正常视角：不叠加机体滚转，避免看东西时画面跟着机体倾斜
        if (state.freeLook) {
            return;
        }
        float partial = (float) event.getRenderPartialTicks();
        double viewYaw = mc.player.prevRotationYaw
                + (mc.player.rotationYaw - mc.player.prevRotationYaw) * partial;
        double viewPitch = mc.player.prevRotationPitch
                + (mc.player.rotationPitch - mc.player.prevRotationPitch) * partial;
        // 机体右翼相对视角平面的滚转：筋斗/越顶连续，不会在机头垂直时突然翻 180°
        double roll = FlightMath.cameraRollDegrees(state, viewYaw, viewPitch);
        if (state.returningFromFreeLook) {
            // 回正阶段把相机滚转从 0 平滑恢复到机体滚转，避免松手瞬间跳一下
            roll *= FlightMath.clamp(state.returnTicks / (double) FREE_LOOK_RETURN_TICKS, 0.0D, 1.0D);
        }
        event.setRoll((float) roll);
    }

    // ===== 非 CUSTOM：普通喷气上升 / 潜行滑翔 =====

    private void tickNonCustom(EntityPlayer player, FlightState state, Minecraft mc, boolean hasPack) {
        boolean jump = mc.gameSettings.keyBindJump.isKeyDown();
        int fuel = FlightManager.getClientFuelDamage(player);
        int fuelMax = FlightManager.getFuelMax(player);
        boolean fuelOk = player.isCreative() || fuel < fuelMax;
        boolean ascend = jump && hasPack && fuelOk && !player.capabilities.isFlying;

        if (ascend) {
            state.phase = FlightPhase.JETPACK_ASCENT;
            state.gliding = false;
            player.motionY = Math.min(player.motionY + FlightConfig.ASCENT_ACCEL, FlightConfig.ASCENT_MAX_RISE);
            player.fallDistance = 0.0F;
            return;
        }

        if (state.phase != FlightPhase.OFF) {
            state.phase = FlightPhase.OFF;
        }
        boolean glide = hasPack && player.isSneaking() && !player.onGround
                && player.motionY < -0.10D && !player.capabilities.isFlying;
        state.gliding = glide;
        if (glide) {
            double motion = Math.min(0.08D, -0.1D - player.motionY);
            player.motionY += motion;
            Vec3d look = player.getLookVec();
            player.motionX += look.x * motion;
            player.motionZ += look.z * motion;
            player.jumpMovementFactor += 0.03F;
            player.fallDistance = 0.0F;
        }
    }

    // ===== CUSTOM：自定义物理 + 鼠标飞控 =====

    private void tickCustom(EntityPlayer player, FlightState state, Minecraft mc) {
        state.customTicks++;
        if (player.onGround || player.isDead || player.isRiding()
                || player.isInWater() || player.isInLava() || player.dimension != state.dimension) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] CUSTOM 退出（环境/落地）: onGround={} dead={} riding={} water={} lava={} dim={}/{} pos=({},{},{})",
                        player.onGround, player.isDead, player.isRiding(), player.isInWater(), player.isInLava(),
                        player.dimension, state.dimension, player.posX, player.posY, player.posZ);
            }
            exitCustom(player, state);
            return;
        }

        int fuel = FlightManager.getClientFuelDamage(player);
        int fuelMax = FlightManager.getFuelMax(player);
        if (!player.isCreative()) {
            if (state.phase == FlightPhase.CUSTOM_POWERED && fuel >= fuelMax) {
                if (FlightConfig.DEBUG_LOG) {
                    TGCEAddon.getLogger().info("[Flight] 燃油耗尽 → CUSTOM_GLIDE");
                }
                state.phase = FlightPhase.CUSTOM_GLIDE;
                state.throttle = 0.0D;
                state.fuelAccum = 0.0D;
            } else if (state.phase == FlightPhase.CUSTOM_GLIDE && fuel < fuelMax) {
                // 滑翔中重新获得燃料（自动/外部补充）→ 允许重新点火
                if (FlightConfig.DEBUG_LOG) {
                    TGCEAddon.getLogger().info("[Flight] 滑翔中补充燃料 → CUSTOM_POWERED");
                }
                state.phase = FlightPhase.CUSTOM_POWERED;
            }
        } else if (state.phase == FlightPhase.CUSTOM_GLIDE) {
            // 创造模式不耗油，不应停在滑翔
            state.phase = FlightPhase.CUSTOM_POWERED;
        }
        // 1.12.0：T1/T2/T3 背包各自的最小速度（T1=15,T2=20,T3=20 m/s）。
        // 滑翔（燃油耗尽）低于最小速度立即退出；动力状态给进入后的 60 tick(3s) 加速宽限，
        // 之后仍低于最小速度也退出（避免站定/低油门无限低速飞行）。
        FlightProfile profile = FlightManager.getFlightProfile(player);
        double speedNow = state.velocity.lengthVector();
        if (state.phase == FlightPhase.CUSTOM_GLIDE && speedNow < profile.vMinSpeed) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] 滑翔速度过低（{} m/s < 最小 {}）→ 退出 CUSTOM",
                        speedNow, profile.vMinSpeed);
            }
            exitCustom(player, state);
            return;
        }
        if (state.phase == FlightPhase.CUSTOM_POWERED && state.customTicks > 60
                && speedNow < profile.vMinSpeed) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] 飞行速度过低（{} m/s < 最小 {}）→ 退出 CUSTOM",
                        speedNow, profile.vMinSpeed);
            }
            exitCustom(player, state);
            return;
        }

        FlightInput in = new FlightInput();
        // W 推杆低头=-1，S 拉杆抬头=+1；A 左滚=-1，D 右滚=+1
        in.manualPitch = (mc.gameSettings.keyBindBack.isKeyDown() ? 1.0D : 0.0D)
                - (mc.gameSettings.keyBindForward.isKeyDown() ? 1.0D : 0.0D);
        in.manualRoll = (mc.gameSettings.keyBindRight.isKeyDown() ? 1.0D : 0.0D)
                - (mc.gameSettings.keyBindLeft.isKeyDown() ? 1.0D : 0.0D);
        // 生存模式燃料耗尽（CUSTOM_GLIDE）不能推油门；创造模式不耗油，始终可推
        boolean canThrottleUp = player.isCreative() || fuel < fuelMax;
        in.throttleUp = isDown(ClientProxy.keyFlightThrottleUp) && canThrottleUp;
        in.throttleDown = isDown(ClientProxy.keyFlightThrottleDown);

        // 渲染插值：记录上一 tick 的 bank（相机滚转/俯仰梯用 prev→current 插值，避免 20Hz 台阶）
        state.prevBankDeg = state.bankDeg;
        state.prevHeadingDeg = state.headingDeg;
        state.prevForward = state.forward;
        FlightController.update(state, profile, in, FlightConfig.TICK_SECONDS);
        Vec3d disp = FlightPhysics.step(state, profile, FlightConfig.TICK_SECONDS, FlightConfig.SUBSTEPS);
        double oldPosX = player.posX;
        double oldPosY = player.posY;
        double oldPosZ = player.posZ;
        player.move(MoverType.SELF, disp.x, disp.y, disp.z);
        flightMovedThisTick = true;
        flightPrevX = oldPosX;
        flightPrevY = oldPosY;
        flightPrevZ = oldPosZ;
        if (player.collidedHorizontally || player.collidedVertically) {
            FlightPhysics.resolveCollisionVelocity(state, player.collidedHorizontally, player.collidedVertically);
        }
        player.motionX = state.velocity.x / 20.0D;
        player.motionY = state.velocity.y / 20.0D;
        player.motionZ = state.velocity.z / 20.0D;
        player.fallDistance = 0.0F;

        FlightManager.updateGPhysiology(state, player, FlightConfig.TICK_SECONDS);
        state.bankDeg = FlightMath.bankDegrees(state);
        state.headingDeg = smoothDisplayHeading(state.headingDeg,
                FlightMath.velocityHeadingDegrees(state));

        if (player.onGround || player.isInWater() || player.isInLava() || player.isRiding()) {
            if (FlightConfig.DEBUG_LOG) {
                TGCEAddon.getLogger().info("[Flight] CUSTOM 退出（物理后触地/液体）: onGround={} water={} lava={} riding={} pos=({},{},{})",
                        player.onGround, player.isInWater(), player.isInLava(), player.isRiding(),
                        player.posX, player.posY, player.posZ);
            }
            exitCustom(player, state);
            return;
        }
        if (FlightConfig.DEBUG_LOG && player.ticksExisted % 10 == 0) {
            logFlightDebug(player, state, in, profile);
        }
        if (FlightConfig.DEBUG_LOG && player.ticksExisted % 20 == 0) {
            TGCEAddon.getLogger().info("[Flight] CUSTOM phase={} throttle={} speed={} G={} pos=({},{},{}) onGround={}",
                    state.phase, String.format("%.2f", state.throttle),
                    String.format("%.1f", state.velocity.lengthVector()), String.format("%.2f", state.lastGz),
                    String.format("%.1f", player.posX), String.format("%.1f", player.posY),
                    String.format("%.1f", player.posZ), player.onGround);
        }
    }

    private static boolean isDown(KeyBinding key) {
        return key != null && key.isKeyDown();
    }

    /**
     * 1.15.2：玩家飞控细化调试（每 10 tick 一行，前缀 [Flight-DBG]）。
     * 同时输出：鼠标/镜头朝向与飞控 aimDir、输入摇杆/油门键、控制器请求 G/升力系数、
     * 姿态/角速度/舵面、实际 G、自由观察状态等，便于分析飞控手感。
     */
    private static void logFlightDebug(EntityPlayer player, FlightState state, FlightInput in, FlightProfile profile) {
        float[] att = FlightMath.yawPitchRoll(state);
        Vec3d mouseLook = FlightMath.lookVec(player.rotationYaw, player.rotationPitch);
        Vec3d aim = state.aimDir == null ? state.forward : state.aimDir;
        double aimYaw = Math.toDegrees(Math.atan2(-aim.x, aim.z));
        double aimPitch = Math.toDegrees(-Math.asin(FlightMath.clamp(aim.y, -1.0D, 1.0D)));
        Vec3d frozen = state.frozenAimDir == null ? state.forward : state.frozenAimDir;
        String msg = String.format(
                "[Flight-DBG] t=%d profile=%s phase=%s freeLook=%s returning=%s returnTicks=%d "
                        + "mouseYaw=%.1f mousePitch=%.1f mouseLook=(%.2f,%.2f,%.2f) "
                        + "aimYaw=%.1f aimPitch=%.1f aim=(%.2f,%.2f,%.2f) "
                        + "frozenYaw=%.1f frozenPitch=%.1f frozenAim=(%.2f,%.2f,%.2f) "
                        + "manualPitch=%.2f manualRoll=%.2f throttleUp=%s throttleDown=%s throttle=%.2f speed=%.1f "
                        + "G=%.2f cmdG=%.2f clReq=%.3f clMax=%.2f pullScale=%.2f liftSign=%.1f "
                        + "aimErr=%.1f latErr=%.1f vertErr=%.1f "
                        + "bodyYaw=%.1f bodyPitch=%.1f bank=%.1f heading=%.1f "
                        + "rates=(roll=%.2f,pitch=%.2f,yaw=%.2f) surfaces=(elev=%.2f,ail=%.2f,rud=%.2f) "
                        + "loopPull=%s inverted=%s locked=%s gPos=%.2f gNeg=%.2f "
                        + "fwd=(%.2f,%.2f,%.2f) vel=(%.2f,%.2f,%.2f) pos=(%.1f,%.1f,%.1f) onGround=%s",
                player.ticksExisted, profile.id, state.phase, state.freeLook,
                state.returningFromFreeLook, state.returnTicks,
                player.rotationYaw, player.rotationPitch, mouseLook.x, mouseLook.y, mouseLook.z,
                aimYaw, aimPitch, aim.x, aim.y, aim.z,
                state.frozenYaw, state.frozenPitch, frozen.x, frozen.y, frozen.z,
                in.manualPitch, in.manualRoll, in.throttleUp, in.throttleDown, state.throttle,
                state.velocity.lengthVector(), state.lastGz, state.debugCmdG, state.debugClReq,
                profile.clMax, state.debugPullScale, state.debugLiftSign,
                state.debugAimErrDeg, state.debugLateralErrDeg, state.debugVerticalErrDeg,
                att[0], att[1], state.bankDeg, state.headingDeg,
                state.rollRate, state.pitchRate, state.yawRate,
                state.elevator, state.aileron, state.rudder,
                state.loopPull, state.invertedMode, state.controlLocked,
                state.gPosDepth, state.gNegDepth,
                state.forward.x, state.forward.y, state.forward.z,
                state.velocity.x, state.velocity.y, state.velocity.z,
                player.posX, player.posY, player.posZ, player.onGround);
        TGCEAddon.getLogger().info(msg);
    }

    /**
     * 1.13.6：只要处于第三人称且 rotationPitch 超出 [-90,90]，就把玩家视角（及其 freeLook
     * 的 frozen/returnStart 角度）归一化成等价方向。不再限定必须处于 CUSTOM 阶段 ——
     * 从第一人称越顶状态退出飞行后切第三人称也必须立即修正。
     */
    private static void normalizeThirdPersonLook(EntityPlayer player, FlightState state) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.gameSettings.thirdPersonView == 0) {
            return;
        }
        if (player == null || (player.rotationPitch >= -90.0F && player.rotationPitch <= 90.0F)) {
            return;
        }
        FlightManager.normalizeLookToVanilla(player);
        if (state != null) {
            float[] f = normalizeYawPitch(state.frozenYaw, state.frozenPitch);
            state.frozenYaw = f[0];
            state.frozenPitch = f[1];
            float[] r = normalizeYawPitch(state.returnStartYaw, state.returnStartPitch);
            state.returnStartYaw = r[0];
            state.returnStartPitch = r[1];
        }
    }

    /** 把可能越过 ±90 的 yaw/pitch 归一化成原版等价表示（保持视线方向不变）。 */
    private static float[] normalizeYawPitch(float yaw, float pitch) {
        Vec3d look = FlightMath.lookVec(yaw, pitch);
        double hLen = Math.sqrt(look.x * look.x + look.z * look.z);
        float ny = hLen > 1.0E-3D
                ? (float) Math.toDegrees(Math.atan2(-look.x, look.z)) : yaw;
        float np = (float) Math.toDegrees(
                -Math.asin(FlightMath.clamp(look.y, -1.0D, 1.0D)));
        return new float[]{ny, np};
    }

    /**
     * HUD 航向平滑：直飞时机头/速度的微小偏航修正不应让航向带左右抽动。
     * 小于 0.10° 的变化保持不动（死区），真正转向时按 0.35 系数平滑跟随。
     */
    private static double smoothDisplayHeading(double current, double target) {
        double d = target - current;
        while (d > 180.0D) {
            d -= 360.0D;
        }
        while (d < -180.0D) {
            d += 360.0D;
        }
        if (Math.abs(d) < 0.10D) {
            return current;
        }
        double h = current + d * 0.35D;
        h %= 360.0D;
        if (h < 0.0D) {
            h += 360.0D;
        }
        return h;
    }

    // ===== 自由观察 =====

    private void updateFreeLook(EntityPlayer player, FlightState state, Minecraft mc, boolean allowTransitions) {
        boolean held = isDown(ClientProxy.keyFlightFreeLook) && mc.currentScreen == null;
        if (held) {
            if (!state.freeLook) {
                state.freeLook = true;
                state.returningFromFreeLook = false;
                state.returnTicks = 0;
                state.frozenYaw = player.rotationYaw;
                state.frozenPitch = player.rotationPitch;
                state.frozenAimDir = state.aimDir;
            }
            state.aimDir = state.frozenAimDir;
            return;
        }
        if (state.freeLook) {
            state.freeLook = false;
            state.returningFromFreeLook = true;
            state.returnTicks = 0;
            state.returnStartYaw = player.rotationYaw;
            state.returnStartPitch = player.rotationPitch;
            state.aimDir = state.frozenAimDir;
        }
        if (state.returningFromFreeLook) {
            if (allowTransitions) {
                state.returnTicks++;
            }
            applyReturnPose(player, state);
            state.aimDir = state.frozenAimDir;
            if (state.returnTicks >= FREE_LOOK_RETURN_TICKS) {
                state.returningFromFreeLook = false;
                state.returnTicks = 0;
                player.rotationYaw = state.frozenYaw;
                player.rotationPitch = state.frozenPitch;
                state.aimDir = FlightMath.lookVec(state.frozenYaw, state.frozenPitch);
                state.frozenAimDir = state.aimDir;
            }
        } else {
            state.aimDir = FlightMath.lookVec(player.rotationYaw, player.rotationPitch);
        }
    }

    private static void applyReturnPose(EntityPlayer player, FlightState state) {
        float t = (float) FlightMath.clamp(state.returnTicks / (double) FREE_LOOK_RETURN_TICKS, 0.0D, 1.0D);
        player.rotationYaw = lerpAngle(state.returnStartYaw, state.frozenYaw, t);
        player.rotationPitch = state.returnStartPitch + (state.frozenPitch - state.returnStartPitch) * t;
    }

    private static float lerpAngle(float from, float to, float t) {
        float d = (to - from) % 360.0F;
        if (d > 180.0F) {
            d -= 360.0F;
        } else if (d < -180.0F) {
            d += 360.0F;
        }
        return from + d * t;
    }

    // ===== 退出与网络 =====

    private static void exitCustom(EntityPlayer player, FlightState state) {
        FlightManager.exitCustomToWalking(state, player);
        state.freeLook = false;
        state.returningFromFreeLook = false;
        state.returnTicks = 0;
        state.dimension = Integer.MIN_VALUE;
        if (FlightConfig.DEBUG_LOG) {
            TGCEAddon.getLogger().info("[Flight] CLIENT 退出 CUSTOM → OFF（走路）");
        }
    }

    private void syncState(EntityPlayer player, FlightState state, boolean force) {
        boolean active = state.phase != FlightPhase.OFF || state.gliding;
        long now = player.world == null ? 0L : player.world.getTotalWorldTime();
        boolean changed = force
                || state.phase != lastSentPhase
                || state.gliding != lastSentGliding
                || Math.abs(state.throttle - lastSentThrottle) > 1.0E-4D;
        boolean shouldSend = active
                ? (changed || now - lastSyncTime >= 5L)
                : (wasActive || changed);
        if (!shouldSend) {
            return;
        }
        PacketHandler.sendToServer(new FlightSyncMessage(state.phase, state.throttle, state.gliding));
        lastSentPhase = state.phase;
        lastSentGliding = state.gliding;
        lastSentThrottle = state.throttle;
        lastSyncTime = now;
        wasActive = active;
    }
}
