package com.teamytz.tgceaddon.mixin.ds;

import com.teamytz.tgceaddon.nuke.NukeDamageContext;

import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 核弹重做（docs/18，1.22.1）：核弹伤害不触发 DynamicStealth 的攻击/刺杀联动。
 *
 * <p>背景：DS 在 LivingDeathEvent 里判定「目标没看见杀手、不是被动、未在找杀手」的击杀为刺杀，
 * 给杀手施加 soul sight / 隐身 / 夜视 增益；在 LivingHurtEvent 里还会把
 * {@code trueSource == immediateSource} 的伤害当近战，按手持武器套潜行攻击倍率/效果。
 * 原版爆炸伤害 {@code DamageSource.causeExplosionDamage(explosion)} 绑定射手时 trueSource ==
 * immediateSource == 玩家，因此核弹伤害被 DS 误判为近战隐蔽击杀 → 触发刺杀增益。</p>
 *
 * <p>修复（仅当 {@link NukeDamageContext#isActive()} 为 true，即正在同步结算核弹伤害时生效）：</p>
 * <ul>
 *   <li>{@code entityAttackedPre}：在近战/潜行攻击分支入口（该分支最后的 {@code Sight.canSee} 调用前）
 *       cancel 方法，跳过武器倍率/药水效果/StealthAttackEvent（不影响此前的 threat 记录与隐身移除等逻辑）；</li>
 *   <li>{@code entityDeathPre}：Redirect 刺杀判定的 {@code EventBus.post} 调用，核弹伤害期间对一个
 *       {@code AssassinationEvent} 返回 true（伪装成事件被取消；事件本身仍照常 post 给其他监听者），
 *       DS 于是跳过整个刺杀增益分支。</li>
 * </ul>
 *
 * <p>非核弹伤害原样透传。目标类为 DynamicStealth 的 mod 类（非 MC 混淆名），全部 remap=false。</p>
 */
@Mixin(targets = "com.fantasticsource.dynamicstealth.DynamicStealth", remap = false)
public abstract class MixinDynamicStealthNuke {

    /**
     * 跳过 DS 在 entityAttackedPre 末尾的「近战 / 潜行攻击」分支。
     * 该分支的入口条件是 isMelee && attacker.isEntityAlive() && !isFullBypass(attacker)；
     * 注入点选在分支体内第一次 {@code Sight.canSee(EntityLivingBase, Entity, boolean)} 调用前，
     * 该方法中仅此一处调用；cancel 即从 entityAttackedPre 返回（该分支是方法的最后一段语句）。
     */
    @Inject(
            method = "entityAttackedPre(Lnet/minecraftforge/event/entity/living/LivingHurtEvent;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/fantasticsource/dynamicstealth/server/senses/sight/Sight;canSee(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;Z)Z",
                    remap = false
            ),
            cancellable = true,
            remap = false
    )
    private static void tgceaddon$skipNukeHurtInteraction(LivingHurtEvent event, CallbackInfo ci) {
        if (NukeDamageContext.isActive()) {
            ci.cancel();
        }
    }

    /**
     * 核弹击杀不触发 DS 刺杀增益：Redirect entityDeathPre 中刺杀判定的 EventBus.post 调用。
     * 事件仍 post（其它模组监听者不遗漏），但对 DS 返回 true（= 事件被取消），其后的增益发放被跳过。
     */
    @Redirect(
            method = "entityDeathPre(Lnet/minecraftforge/event/entity/living/LivingDeathEvent;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraftforge/fml/common/eventhandler/EventBus;post(Lnet/minecraftforge/fml/common/eventhandler/Event;)Z",
                    remap = false
            ),
            remap = false
    )
    private static boolean tgceaddon$suppressNukeAssassination(EventBus bus, Event event) {
        boolean canceled = bus.post(event);
        if (NukeDamageContext.isActive() && event != null
                && "com.fantasticsource.dynamicstealth.server.event.attacks.AssassinationEvent"
                .equals(event.getClass().getName())) {
            return true; // DS 侧表现为「事件被取消」→ 跳过刺杀增益
        }
        return canceled;
    }
}
