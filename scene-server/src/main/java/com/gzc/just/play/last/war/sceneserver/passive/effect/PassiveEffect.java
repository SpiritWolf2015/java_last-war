package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 被动效果对象（对齐 C++ `SSPassitiveEffect_*`）。
 * <p>
 * 注意：这不是 SkillEffect，不走 EffectMgr 生命周期；它由 PassiveSkillInstance 直接触发/心跳驱动。
 */
public interface PassiveEffect {

    PassiveEffectType getType();

    /**
     * 触发。
     *
     * @param owner 被动归属者（C++ master）
     * @param target 触发目标（C++ target）
     * @param para1 触发参数1（常见：本次伤害值）
     * @param para2 触发参数2
     * @param para3 触发参数3
     */
    void trigger(GameUnit owner, GameUnit target, int para1, int para2, int para3, long nowMillis);

    /**
     * 是否长时效果：true 表示需要在心跳中持续更新（对齐 C++ IfLongTimeEffect）。
     */
    default boolean isLongTimeEffect() {
        return false;
    }

    /** 心跳更新（仅长时效果会被调用）。 */
    default void onHeartBeat(long nowMillis, int tickSpan) {
        // 默认空实现，由子接口按需覆写
    }

    /** 是否已结束：结束后会从 keeped 列表移除。 */
    default boolean isFinished() {
        return true;
    }
}
