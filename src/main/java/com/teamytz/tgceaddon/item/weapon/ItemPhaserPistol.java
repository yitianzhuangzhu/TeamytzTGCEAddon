package com.teamytz.tgceaddon.item.weapon;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import com.teamytz.tgceaddon.item.weapon.mode.GunMode;

import net.minecraft.util.ResourceLocation;
import techguns.TGSounds;
import techguns.api.guns.GunHandType;
import techguns.items.guns.EnumCrosshairStyle;
import techguns.items.guns.ProjectileSelector;
import techguns.items.guns.ammo.AmmoTypes;

/**
 * 相位手枪（0.49.0）—— 照相位步枪的模式做的**单手枪**。
 *
 * <p>与步枪的区别：单手持、射速更快、弹匣更小、单发（半自动）、光束寿命相同；
 * 三档机制（击晕 / 击杀 / 挖掘）与步枪完全一致，伤害类型同样是独立的「相位」。</p>
 *
 * <p>模型 {@code ModelPhaserPistol} 由 .bbmodel 直接生成，geardisplay 组的
 * knock / kill / mining 三个元素作为档位指示灯。</p>
 */
public class ItemPhaserPistol extends GenericGunModeBase {

    public static ItemPhaserPistol INSTANCE;

    /** 射速（tick/发）：比步枪(5)更快 */
    public static final int FIRE_INTERVAL = 5;

    public ItemPhaserPistol(String name) {
        super(name,
                new ProjectileSelector<>(AmmoTypes.ENERGY_CELL, new ModeBeamProjectile.Factory()),
                /*semiAuto*/ false,   // 与步枪一致：按住左键持续开火（true 会变成点射）
                /*minFiretime*/ FIRE_INTERVAL,
                /*clipsize*/ 120,      // 0.50.0：按需求放大到 120
                /*reloadtime*/ 40,
                /*damage*/ 0.0f,
                TGSounds.BEAMGUN_FIRE,
                TGSounds.LASERGUN_RELOAD,
                /*TTL*/ 100,
                /*accuracy*/ 0.0f);
        INSTANCE = this;

        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);

        this.setFiresoundStart(TGSounds.BEAMGUN_START);
        this.setMaxLoopDelay(10);
        this.setRecoiltime(8);
        this.setCheckRecoil();
        this.setBulletSpeed(80.0f);     // 手枪射程略短
        this.setPenetration(0.4f);
        this.setHandType(GunHandType.ONE_HANDED);
        this.setCrossHair(EnumCrosshairStyle.TRI);

        // 贴图：客户端首帧会被 PhaserTexture 替换成"边缘扩散"版本
        this.setTexture(new ResourceLocation(TGCEAddon.MODID, "textures/items/phaser_pistol"));

        this.setModes(
                GunMode.stun("stun", 0.5f, 80, 1),
                GunMode.kill("kill", 0.0f, 0.20f, 0.10f),
                // 挖掘：每 tick 累积 4.5 点（原 1.5 的三倍），硬度不限，掉落正常
                GunMode.mine("mine", 0.0f, 4.5f, -1.0f, true)
        );
    }
}
