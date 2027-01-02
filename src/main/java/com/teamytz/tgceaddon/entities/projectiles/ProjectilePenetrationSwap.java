package com.teamytz.tgceaddon.entities.projectiles;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import techguns.entities.projectiles.AdvancedBulletProjectile;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * 把科技枪的普通子弹替换成会穿方块的版本（0.37.0）。
 *
 * <p>背景：科技枪的枪（玩家用的枪、NPC 的枪）生成的是它自己的 {@code GenericProjectile} 类，
 * 我们没法改它的 {@code onHit}。所以这里在实体**进世界的那一刻**做替换：
 * 取消原实体、用同样的参数生成一个 {@link PenetratingBulletProjectile}（它的子类），
 * 于是所有普通子弹（含玩家开枪）都能穿过树叶/玻璃。</p>
 *
 * <p><b>不替换</b>（＝被方块挡住，符合设计）：</p>
 * <ul>
 *   <li>火箭弹 / 导弹：{@code RocketProjectile}、{@code GuidedMissileProjectile} 等</li>
 *   <li>高爆弹：{@code GenericProjectileExplosive}、榴弹 {@code Grenade*} 等</li>
 *   <li>光束/激光/电弧：{@code LaserProjectile}、{@code AbstractBeamProjectile}、
 *       {@code NDRProjectile}、{@code TeslaProjectile} 等</li>
 * </ul>
 * <p>实现上只对 {@code GenericProjectile}（精确类）与 {@code AdvancedBulletProjectile} 做替换，
 * 其余子类一律放过 —— 这样新增/未见过的特殊弹丸默认是"被挡住"，不会误穿透。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class ProjectilePenetrationSwap {

    /** 替换诊断开关（打一枪地面时看日志里"[穿透] 字段拷贝完成"） */
    public static final boolean DEBUG_SWAP = false;   // 需要排查时改 true

    private ProjectilePenetrationSwap() {
    }

    @SubscribeEvent
    public static void onJoinWorld(EntityJoinWorldEvent event) {
        if (event.getWorld() == null || event.getWorld().isRemote) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity == null
                || entity instanceof PenetratingBulletProjectile
                || entity instanceof PenetratingAdvancedBulletProjectile) {
            return;
        }
        // 0.71.4：**按源类型分派**，保证外观与原来一致。
        // 科技枪按实体类选渲染器（GenericProjectile=黄色普通弹，AdvancedBulletProjectile=蓝色高级弹），
        // 统一替换成同一个类会让普通弹变成高级弹的外观。
        Class<?> clazz = entity.getClass();
        boolean advanced = entity instanceof AdvancedBulletProjectile;
        if (clazz != GenericProjectile.class && !advanced) {
            return;
        }
        GenericProjectile src = (GenericProjectile) entity;
        try {
            GenericProjectile replacement = copyToPenetrating(src, advanced);
            if (replacement != null) {
                event.setCanceled(true);            // 原子弹不进世界
                event.getWorld().spawnEntity(replacement);
            }
        } catch (Throwable t) {
            // 替换失败绝不能影响正常射击：让原来的子弹照常飞
            TGCEAddon.getLogger().warn("[穿透] 子弹替换失败，保留原弹丸", t);
        }
    }

    /**
     * 造一个会穿方块的副本（advanced=true 时保持高级子弹外观）。
     *
     * <h3>0.71.7 根治：反射全字段拷贝</h3>
     * <p>以前只手工挑了几个字段（damage/speed/ttl/...），漏掉了 {@code spread}、
     * {@code firePos}、以及科技枪内部各种状态字段 —— 这正是"命中特效/散布/枪口偏移
     * 与原版不一致"的根源。</p>
     *
     * <p>现在把 {@code GenericProjectile} 声明的<b>全部非静态字段</b>原样拷过去，
     * 只额外修正位置/朝向/速度（这些由 Entity 基类持有，且新实体必须重新定位）。
     * 以后科技枪加字段也会自动跟上，不需要再逐个补。</p>
     */
    private static GenericProjectile copyToPenetrating(GenericProjectile src, boolean advanced) throws Exception {
        EntityLivingBase shooter = (EntityLivingBase) readObject(src, "shooter");

        // 先用"占位参数"构造，真正的值稍后由全字段拷贝覆盖
        GenericProjectile bullet;
        if (advanced) {
            bullet = new PenetratingAdvancedBulletProjectile(
                    src.world, shooter, 1.0F, 1.0F, 20, 0.0F,
                    0.0F, 0.0F, 0.0F, 1.0F, false, EnumBulletFirePos.CENTER);
        } else {
            bullet = new PenetratingBulletProjectile(
                    src.world, shooter, 1.0F, 1.0F, 20, 0.0F,
                    0.0F, 0.0F, 0.0F, 1.0F, false, EnumBulletFirePos.CENTER);
        }

        // 全字段拷贝（GenericProjectile 及其子类的所有非静态字段）
        copyAllProjectileFields(src, bullet);

        // 位置/朝向/速度：Entity 基类字段，新实体必须自己定位
        bullet.setPositionAndRotation(src.posX, src.posY, src.posZ, src.rotationYaw, src.rotationPitch);
        bullet.prevRotationYaw = src.rotationYaw;
        bullet.prevRotationPitch = src.rotationPitch;
        bullet.lastTickPosX = src.posX;
        bullet.lastTickPosY = src.posY;
        bullet.lastTickPosZ = src.posZ;
        bullet.motionX = src.motionX;
        bullet.motionY = src.motionY;
        bullet.motionZ = src.motionZ;

        // 伤害归属（shooter 已被全字段拷贝覆盖，这里兜底一次）
        if (shooter != null) {
            writeObject(bullet, "shooter", shooter);
        }
        return bullet;
    }

    /**
     * 反射把 {@code GenericProjectile} 起（到 Entity 之前）的所有非静态字段原样复制。
     *
     * <p>跳过 {@code final} 与 {@code static}；单个字段失败只记日志不中断，
     * 保证"能拷多少拷多少"，绝不会因为一处反射失败导致子弹不生成。</p>
     */
    private static void copyAllProjectileFields(GenericProjectile src, GenericProjectile dst) {
        int copied = 0;
        int failed = 0;
        for (Class<?> c = GenericProjectile.class; c != null && c != Entity.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(mod) || java.lang.reflect.Modifier.isFinal(mod)) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    f.set(dst, f.get(src));
                    copied++;
                } catch (Throwable t) {
                    failed++;
                }
            }
        }
        if (DEBUG_SWAP) {
            TGCEAddon.getLogger().info("[穿透] 字段拷贝完成：成功 {}，跳过 {}", copied, failed);
        }
    }

    // ===== 反射小工具（techguns 的字段是包私有，只能反射读）=====

    private static Field field(Class<?> clazz, String name) throws NoSuchFieldException {
        Class<?> c = clazz;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static float readFloat(Object o, String name) throws Exception {
        return field(o.getClass(), name).getFloat(o);
    }

    private static int readInt(Object o, String name) throws Exception {
        return field(o.getClass(), name).getInt(o);
    }

    private static boolean readBoolean(Object o, String name) throws Exception {
        return field(o.getClass(), name).getBoolean(o);
    }

    private static Object readObject(Object o, String name) throws Exception {
        return field(o.getClass(), name).get(o);
    }

    private static void writeObject(Object o, String name, Object value) throws Exception {
        field(o.getClass(), name).set(o, value);
    }
}