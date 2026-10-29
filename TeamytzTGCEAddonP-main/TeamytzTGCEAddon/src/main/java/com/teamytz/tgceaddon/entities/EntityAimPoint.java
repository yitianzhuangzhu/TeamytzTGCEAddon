package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.List;

/**
 * 虚拟瞄点（0.33.1）—— 头瞄"按方向开火"用的一个假目标。
 *
 * <p>各炮塔的 {@code tryFire(EntityLivingBase)} 都是"瞄准某个实体的位置开火"，
 * 而头瞄开火只需要一个**方向**。为免给每座炮塔各加一条"按方向开火"的分支，
 * 这里构造一个不进入世界的空实体放在瞄准射线上，交给原有开火逻辑复用
 * —— 炮弹/光束照常沿该方向飞出，命中谁由弹道碰撞决定。</p>
 *
 * <p>它永不 spawn 到世界里（只作为参数传进去），所以没有碰撞、没有 AI、不会被攻击。</p>
 */
public class EntityAimPoint extends EntityLivingBase {

    public EntityAimPoint(World world) {
        super(world);
        this.setSize(0.05F, 0.05F);
        this.setInvisible(true);
        this.setNoGravity(true);
    }

    public EntityAimPoint(World world, Vec3d point) {
        this(world);
        this.setPosition(point.x, point.y, point.z);
    }

    /** 必须先注册最大生命值，否则 EntityLivingBase 构造里的 setHealth(getMaxHealth()) 会 NPE */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getAttributeMap().registerAttribute(net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH)
                .setBaseValue(1.0D);
    }

    @Override
    public boolean isEntityAlive() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public float getEyeHeight() {
        return 0.0F;
    }

    @Override
    public Iterable<ItemStack> getArmorInventoryList() {
        return Collections.emptyList();
    }

    @Override
    public ItemStack getItemStackFromSlot(EntityEquipmentSlot slotIn) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slotIn, ItemStack stack) {
    }

    @Override
    public EnumHandSide getPrimaryHand() {
        return EnumHandSide.RIGHT;
    }
}
