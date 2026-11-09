package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.EntityLivingBase;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一次索敌扫描的**结果名单**（0.40.0）。
 *
 * <p>设计目的：把"**探测**"和"**选择目标**"彻底分开。</p>
 * <ul>
 *   <li>探测阶段：每一种传感器（红外 / 雷达 / 视觉 …）各自扫自己的一批目标，
 *       分别产出自己的名单 —— 这就是本类。</li>
 *   <li>选择阶段：由炮塔自己（{@link TurretTargetSelector}）从合并后的名单里挑一个打。</li>
 * </ul>
 *
 * <p>这样以后加"被动雷达信号""玩家指导"等新传感器时，只需要往名单里再填一路，
 * 完全不用碰炮塔的目标选择逻辑；HUD/调试也能直接列出"谁看到了谁"。</p>
 */
public final class TurretSensorScan {

    /** 每个传感器各自的名单（按传感器优先级顺序插入） */
    private final Map<TurretSensorType, List<EntityLivingBase>> bySensor = new LinkedHashMap<>();
    /** 本次扫描使用的最大探测范围（格） */
    private final double range;

    public TurretSensorScan(double range) {
        this.range = range;
    }

    public double getRange() {
        return this.range;
    }

    /** 记录"某一路传感器探测到了这个目标" */
    public void add(TurretSensorType sensor, EntityLivingBase target) {
        if (sensor == null || target == null) {
            return;
        }
        this.bySensor.computeIfAbsent(sensor, k -> new ArrayList<>()).add(target);
    }

    /** 某一路传感器的名单（可能为空） */
    public List<EntityLivingBase> of(TurretSensorType sensor) {
        List<EntityLivingBase> list = this.bySensor.get(sensor);
        return list == null ? java.util.Collections.emptyList() : list;
    }

    /** 合并去重后的总名单 */
    public List<EntityLivingBase> all() {
        Set<EntityLivingBase> set = new LinkedHashSet<>();
        for (List<EntityLivingBase> list : this.bySensor.values()) {
            set.addAll(list);
        }
        return new ArrayList<>(set);
    }

    public boolean isEmpty() {
        return this.bySensor.isEmpty() || all().isEmpty();
    }

    /**
     * 该目标是被哪一路传感器探测到的（返回优先级最高的那路；都没探测到返回 null）。
     * 优先级 = 名单的插入顺序（红外 → 雷达 → 视觉）。
     */
    public TurretSensorType sensorOf(EntityLivingBase target) {
        for (Map.Entry<TurretSensorType, List<EntityLivingBase>> e : this.bySensor.entrySet()) {
            if (e.getValue().contains(target)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** 调试用：形如 "INFRARED=2, RADAR=0, VISUAL=1" */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<TurretSensorType, List<EntityLivingBase>> e : this.bySensor.entrySet()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(e.getKey()).append('=').append(e.getValue().size());
        }
        return sb.length() == 0 ? "空" : sb.toString();
    }
}
