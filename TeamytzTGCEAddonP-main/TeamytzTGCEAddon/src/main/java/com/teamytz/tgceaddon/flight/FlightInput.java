package com.teamytz.tgceaddon.flight;

/** 一 tick 的飞行输入（玩家/以后 AI 共用）。 */
public final class FlightInput {
    /** 手动俯仰杆 -1..1：W 推杆低头=-1，S 拉杆抬头=+1 */
    public double manualPitch;
    /** 手动滚转杆 -1..1：A 左滚=-1，D 右滚=+1 */
    public double manualRoll;
    /** 油门增/减键（Shift/Z） */
    public boolean throttleUp;
    public boolean throttleDown;
    /**
     * 1.13.2：法向过载限制（G，0 = 不限制）。AI（FB）用 12G，玩家保持 0。
     * 非 0 时只限制控制器自动生成的法向加速度需求，不改变玩家黑视/红视阈值。
     */
    public double gLimit = 0.0D;
}
