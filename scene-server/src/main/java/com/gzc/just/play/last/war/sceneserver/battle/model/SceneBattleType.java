package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗类型枚举。
 *
 * 对齐 C++ `EBattleType` 枚举（SSBattle.h 第119-126行）
 *
 * C++ 枚举值映射：
 * - eBattleType_Free = 0：自由战斗
 * - eBattleType_Room = 1：房间战斗
 * - eBattleType_Match = 2：匹配战斗
 * - eBattleType_Guide1 = 3：引导1战斗
 * - eBattleType_Guide2 = 4：引导2战斗
 */
@Getter
public enum SceneBattleType implements InBattlePojo {
    FREE(0),     // 自由战斗（对齐 C++ eBattleType_Free）
    ROOM(1),     // 房间战斗（对齐 C++ eBattleType_Room）
    MATCH(2),    // 匹配战斗（对齐 C++ eBattleType_Match）
    GUIDE1(3),   // 引导1战斗（对齐 C++ eBattleType_Guide1）
    GUIDE2(4);   // 引导2战斗（对齐 C++ eBattleType_Guide2）

    final int code;

    SceneBattleType(int code) {
        this.code = code;
    }
}
