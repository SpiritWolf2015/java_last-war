package com.gzc.just.play.last.war.sceneserver.ai;

/**
 * 单位 AI 行为访问窄接口：让 {@code GameUnit}（{@code InBattlePojo}）依赖抽象而非
 * {@code InBattleService} 实现（DIP / 规则 4.1 单向依赖）。
 *
 * <p>仅暴露 {@link GameUnit} 持有方需要的方法，不声明四层契约；具体行为由
 * {@link AiBehaviorService} 实现，避免 pojo 直接持有 service 层类型。
 */
public interface AiBehaviorAccess {

    /**
     * 驱动一次 NPC AI 心跳。
     *
     * @param currentTime 当前毫秒时间戳
     * @param tickSpan    本次心跳跨度（毫秒）
     */
    void heartBeat(long currentTime, int tickSpan);

    /**
     * 设置巡逻中心点。
     *
     * @param x      巡逻中心 X
     * @param z      巡逻中心 Z
     * @param radius 巡逻半径
     */
    void setPatrolCenter(float x, float z, float radius);

    /**
     * 返回当前 NPC 分型。
     *
     * @return NPC 分型
     */
    NpcStrategyType getNpcStrategyType();
}
