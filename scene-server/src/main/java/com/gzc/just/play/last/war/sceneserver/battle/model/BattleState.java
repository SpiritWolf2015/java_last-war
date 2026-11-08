package com.gzc.just.play.last.war.sceneserver.battle.model;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗状态枚举 - 与 C++ ESSBattleState 完全对齐。
 *
 * <p>C++ ESSBattleState 枚举值映射：
 * <ul>
 *   <li>eSSBS_SelectHero = 0 → SELECTING_HERO</li>
 *   <li>eSSBS_SelectRune = 1 → SELECTING_RUNE</li>
 *   <li>eSSBS_Loading = 2 → LOADING</li>
 *   <li>eSSBS_Playing = 3 → IN_PROGRESS</li>
 *   <li>eSSBS_Finished = 4 → FINISHED</li>
 * </ul>
 *
 * <p>已删除 C++ 中不存在的状态：WAITING、CANCELLED
 */
public enum BattleState implements InBattlePojo {
    SELECTING_HERO(0),   // 选择英雄阶段（对应 C++ eSSBS_SelectHero）
    SELECTING_RUNE(1),   // 选择符文阶段（对应 C++ eSSBS_SelectRune）
    LOADING(2),          // 加载阶段（对应 C++ eSSBS_Loading）
    IN_PROGRESS(3),      // 战斗进行中（对应 C++ eSSBS_Playing）
    FINISHED(4);         // 战斗已结束（对应 C++ eSSBS_Finished）

    private final int code;

    BattleState(int code) {
        this.code = code;
    }

    /**
     * 获取枚举值对应的数字编码（与 C++ ESSBattleState 完全对齐）
     */
    public int getCode() {
        return code;
    }

    /**
     * 根据数字编码获取对应的 BattleState 枚举
     * @param code 数字编码（0-4）
     * @return 对应的 BattleState 枚举，如果未找到则返回 SELECTING_HERO
     */
    public static BattleState fromCode(int code) {
        for (BattleState state : values()) {
            if (state.code == code) {
                return state;
            }
        }
        return SELECTING_HERO;
    }
}
