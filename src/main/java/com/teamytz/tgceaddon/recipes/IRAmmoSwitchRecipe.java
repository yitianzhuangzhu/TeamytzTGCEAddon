package com.teamytz.tgceaddon.recipes;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModAmmoTypes;
import com.teamytz.tgceaddon.init.ModItems;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import techguns.TGItems;

/**
 * 红外热追踪发射器弹药切换配方（1.11.1，仿科技枪/指令线弹药切换）。
 *
 * <p>合成台：IR 发射器 + 火箭弹 / 空对空导弹 → 切换过变体的 IR 发射器：</p>
 * <ul>
 *   <li>放普通火箭弹 → ammovariant=default → 发射原红外导弹；</li>
 *   <li>放空对空导弹 → ammovariant=aam → 发射空对空导弹（5 秒 +100 m/s 动力段）。</li>
 * </ul>
 * <p>切换后 ammo 重置为 1，与原科技枪/指令线切换配方一致。</p>
 */
public class IRAmmoSwitchRecipe extends ShapelessOreRecipe {

    public IRAmmoSwitchRecipe() {
        super(new ResourceLocation(TGCEAddon.MODID, "ir_missile_ammo_switch"),
                new ItemStack(ModItems.irMissileLauncher),
                new ItemStack(ModItems.irMissileLauncher),
                Ingredient.fromStacks(TGItems.ROCKET, new ItemStack(ModItems.airToAirMissile)));
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        ItemStack gun = ItemStack.EMPTY;
        ItemStack ammo = ItemStack.EMPTY;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty()) {
                continue;
            }
            if (s.getItem() == ModItems.irMissileLauncher) {
                gun = s;
            } else {
                ammo = s;
            }
        }
        if (gun.isEmpty() || ammo.isEmpty()) {
            return super.getCraftingResult(inv);
        }
        ItemStack out = gun.copy();
        NBTTagCompound tags = out.getTagCompound();
        if (tags == null) {
            tags = new NBTTagCompound();
            out.setTagCompound(tags);
        }
        // 按合成台上的弹药确定变体：普通火箭 → default，空对空导弹 → aam
        String variant = ModAmmoTypes.IR_MISSILES.getAmmoVariantKeyfor(ammo, 0);
        tags.setString("ammovariant", variant);
        // 切换后弹药计数重置（与科技枪一致，重新装填新变体弹药）
        tags.setShort("ammo", (short) 1);
        return out;
    }
}
