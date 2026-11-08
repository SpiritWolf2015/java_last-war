package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * BattleSession 生命周期状态枚举（内部状态机，不与 C++ 对齐）。
 *
 * <p>与 {@link com.gzc.just.play.last.war.sceneserver.battle.model.BattleState} 的区别：
 * <ul>
 *   <li>{@code BattleState}：战斗业务状态，对齐 C++ {@code ESSBattleState}</li>
 *   <li>{@code SessionLifecycleState}：Session 线程生命周期状态，管理 prepare/pause/resume/stop</li>
 * </ul>
 */
public enum SessionLifecycleState implements InBattlePojo {
    /** Session 创建后、尚未开始接收 tick。 */
    PREPARING,

    /** Session 正在正常运行。 */
    IN_PROGRESS,

    /** Session 已被暂停（如调试、维护）。 */
    PAUSED,

    /** Session 已停止，进入清理流程。 */
    FINISHED
}
