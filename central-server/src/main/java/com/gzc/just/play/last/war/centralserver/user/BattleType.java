package com.gzc.just.play.last.war.centralserver.user;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 玩家战斗类型（移植 C++ `CentralServer::BattleType`，`CentralServer/CSBattleMgr/CSUser.h:8-14`）。
 */
public enum BattleType implements ProcessPojo {

    /** 自由中 */
    Free,
    /** 房间中 */
    Room,
    /** 匹配中 */
    Match,
    /** 引导 1 中 */
    Guide1,
    /** 引导 2 中 */
    Guide2
}
