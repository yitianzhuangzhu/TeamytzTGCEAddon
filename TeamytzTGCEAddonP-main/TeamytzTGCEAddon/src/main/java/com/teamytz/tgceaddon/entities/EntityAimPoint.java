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

    /**
     * 注意：**不要**覆写 applyEntityAttributes() 再注册一次 MAX_HEALTH。
     * 1.12.2 的 {@code EntityLivingBase.applyEntityAttributes()} 本身就注册了
     * MAX_HEALTH / MOVEMENT_SPEED / ATTACK_DAMAGE 等默认属性，重复注册会抛
     * {@code IllegalArgumentException: Attribute is already registered!}
     * （0.33.2 实测：构造虚拟瞄点即抛异常，导致头瞄开火完全无效）。
     */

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
