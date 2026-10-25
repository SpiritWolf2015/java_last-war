package com.gzc.just.play.last.war.centralserver.user;

/**
 * 玩家战斗状态（移植 C++ `CentralServer::BattleState`，`CentralServer/CSBattleMgr/CSUser.h:16-21`）。
 */
public enum BattleState {

    /** 空闲：在大厅，未参与对局 */
    Free,
    /** 等待：已匹配，等待战场分配 */
    Wait,
    /** 异步中：跨服消息往返途中 */
    Async,
    /** 战斗中：已进入 SS 的 CSSBattle */
    Play
}
