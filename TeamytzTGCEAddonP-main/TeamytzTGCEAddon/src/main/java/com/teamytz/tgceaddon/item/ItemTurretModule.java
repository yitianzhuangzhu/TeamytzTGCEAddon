package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.TurretModule;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.List;

/**
 * 炮塔传感器模块物品（0.32.0 新增）：雷达 / 红外 / 头瞄。
 *
 * <p>放进炮塔基座的任意一个升级槽（共 3 个）即被识别：GUI 左侧对应图标从黑白切彩色。
 * 真正的索敌机制下一步实现，见 {@link TurretModule} 与
 * {@code EntityBaseTurret#canSensorPerceive}。</p>
 */
public class ItemTurretModule extends Item {

    private final TurretModule module;

    public ItemTurretModule(String name, TurretModule module) {
        this.module = module;
        this.setRegistryName(new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    public TurretModule getModule() {
        return this.module;
    }

    /** 悬浮提示：语言键 item.tgceaddon.&lt;name&gt;.tip / tip2 ... */
    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        for (int i = 1; i <= 4; i++) {
            String key = "item." + TGCEAddon.MODID + "." + this.getRegistryName().getResourcePath()
                    + (i == 1 ? ".tip" : ".tip" + i);
            String line = I18n.format(key);
            if (!line.equals(key)) {
                tooltip.add(line);
            }
        }
    }
}
