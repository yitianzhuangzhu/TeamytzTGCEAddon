package com.teamytz.tgceaddon.mixin;

import net.minecraft.entity.EntityCreature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.13.4：Techguns 僵尸矿工近战 AI 空目标崩溃兜底。
 *
 * <p>崩溃栈：{@code techguns.entities.ai.EntityAIAttackTGMelee.func_75246_d} 第 144 行
 * 在攻击目标为 null 时直接访问 target.posX → NPE（Ticking entity，僵尸矿工）。
 * 这是 Techguns 自身 AI 的竞态缺陷，与本模组逻辑无关；这里仅在 updateTask 入口发现
 * attackTarget 为 null 时取消本次 AI tick，避免服务端崩溃。</p>
 */
@Mixin(value = techguns.entities.ai.EntityAIAttackTGMelee.class, remap = false)
public abstract class MixinEntityAIAttackTGMeleeGuard {

    @Shadow(remap = false)
    protected EntityCreature attacker;

    @Inject(method = "func_75246_d", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$guardNullAttackTarget(CallbackInfo ci) {
        if (this.attacker == null || this.attacker.getAttackTarget() == null) {
            ci.cancel();
        }
    }
}
