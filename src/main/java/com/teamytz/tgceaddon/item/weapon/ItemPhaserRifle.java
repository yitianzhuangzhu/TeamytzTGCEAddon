package com.teamytz.tgceaddon.item.weapon;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import com.teamytz.tgceaddon.item.weapon.mode.GunMode;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.ModelLoader;
import techguns.TGSounds;
import techguns.api.guns.GunHandType;
import techguns.items.guns.EnumCrosshairStyle;
import techguns.items.guns.ProjectileSelector;
import techguns.items.guns.ammo.AmmoTypes;

/**
 * 相位步枪（0.41.0）—— 取代原先的测试光束枪。
 *
 * <p>机制与测试光束枪一致（右键换挡、三档、{@link ModeBeamProjectile} 光束），差别在：</p>
 * <ul>
 *   <li>伤害类型是独立的**相位**（{@link com.teamytz.tgceaddon.damagesystem.PhaserDamage}）</li>
 *   <li>使用新模型与贴图 {@code items/phaser_rifle.png}</li>
 *   <li><b>geardisplay 组</b>按档位切换显示：模型源里的 {@code kill / knock / mining}
 *       三个指示元素，分别对应 击杀 / 击晕 / 挖掘 三档，通过 {@link ItemMeshDefinition}
 *       切到不同的 item 模型（models/item/phaser_rifle[_stun|_kill|_mine].json）</li>
 * </ul>
 *
 * <p>三档参数与测试光束枪完全一致：击晕（失明/缓慢/挖掘疲劳 II，4 秒）、
 * 击杀（每次 20% 最大生命 + 低于 10% 处决）、挖掘（持续烧穿方块）。</p>
 */
public class ItemPhaserRifle extends GenericGunModeBase {

    public static ItemPhaserRifle INSTANCE;

    /** 射速（tick/发）；光束寿命 10 tick，配合起来看起来是连续光束 */
    public static final int FIRE_INTERVAL = 5;

    /** 各档位对应的 item 模型（geardisplay 指示元素不同） */
    private static ModelResourceLocation MODEL_BASE;
    private static ModelResourceLocation MODEL_STUN;
    private static ModelResourceLocation MODEL_KILL;
    private static ModelResourceLocation MODEL_MINE;

    public ItemPhaserRifle(String name) {
        super(name,
                new ProjectileSelector<>(AmmoTypes.ENERGY_CELL, new ModeBeamProjectile.Factory()),
                /*semiAuto*/ false,
                /*minFiretime*/ FIRE_INTERVAL,
                /*clipsize*/ 200,      // 0.50.0：按需求放大到 200
                /*reloadtime*/ 50,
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
        this.setRecoiltime(10);
        this.setCheckRecoil();
        this.setBulletSpeed(100.0f);
        this.setPenetration(0.5f);
        this.setHandType(GunHandType.TWO_HANDED);
        this.setCrossHair(EnumCrosshairStyle.TRI);

        // 枪体贴图（本枪用原版 item 模型渲染，这份路径给科技枪的 HUD/调试用）
        // 贴图：客户端首帧会被 PhaserTexture 替换成"边缘扩散"版本（同一 ResourceLocation）
        this.setTexture(new ResourceLocation(TGCEAddon.MODID, "textures/items/phaser_rifle"));

        this.setModes(
                // 击晕：0.5 伤害 + 失明/缓慢/挖掘疲劳 II，4 秒
                GunMode.stun("stun", 0.5f, 80, 1),
                // 击杀：每次 20% 最大生命；当前生命 ≤ 10% 直接处决
                GunMode.kill("kill", 0.0f, 0.20f, 0.10f),
                // 挖掘：每 tick 累积 1.5 点，硬度不限，掉落正常
                // 挖掘：每 tick 累积 4.5 点（原 1.5 的三倍），硬度不限，掉落正常
                GunMode.mine("mine", 0.0f, 4.5f, -1.0f, true)
        );
    }

    /**
     * 注册模型：基础模型 + 三个档位模型，并用 {@link ItemMeshDefinition} 按 NBT 档位选择。
     * 这样 geardisplay 里的 击杀/击晕/挖掘 指示元素会随档位亮起。
     */
    public void initModel() {
        MODEL_BASE = mrl("phaser_rifle");
        MODEL_STUN = mrl("phaser_rifle_stun");
        MODEL_KILL = mrl("phaser_rifle_kill");
        MODEL_MINE = mrl("phaser_rifle_mine");

        ModelLoader.registerItemVariants(this, MODEL_BASE, MODEL_STUN, MODEL_KILL, MODEL_MINE);
        ModelLoader.setCustomMeshDefinition(this, stack -> {
            if (!(stack.getItem() instanceof ItemPhaserRifle)) {
                return MODEL_BASE;
            }
            GunMode mode = ((ItemPhaserRifle) stack.getItem()).getMode(stack);
            if (mode == null) {
                return MODEL_BASE;
            }
            switch (mode.id) {
                case "stun":
                    return MODEL_STUN;
                case "kill":
                    return MODEL_KILL;
                case "mine":
                    return MODEL_MINE;
                default:
                    return MODEL_BASE;
            }
        });
    }

    private static ModelResourceLocation mrl(String path) {
        return new ModelResourceLocation(new ResourceLocation(TGCEAddon.MODID, path), "inventory");
    }
}
