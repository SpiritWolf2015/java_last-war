package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 游戏对象阵营枚举 - 完全对齐 C++ 的 EGameObjectCamp 枚举
 *
 * C++ 定义：
 * enum EGameObjectCamp {
 *     eGOCamp_AllEnemy = -1,
 *     eGOCamp_AllPeace = 0,
 *     eGOCamp_1,
 *     eGOCamp_2,
 *     eGOCamp_3,
 *     eGOCamp_4,
 *     eGOCamp_5,
 *     eGOCamp_6,
 * };
 */
public enum GameObjectCamp implements InBattlePojo {
    ALL_ENEMY(-1),    // 对应 C++ 的 eGOCamp_AllEnemy（所有敌人）
    ALL_PEACE(0),     // 对应 C++ 的 eGOCamp_AllPeace（所有友方/和平）
    CAMP_1(1),       // 对应 C++ 的 eGOCamp_1
    CAMP_2(2),       // 对应 C++ 的 eGOCamp_2
    CAMP_3(3),       // 对应 C++ 的 eGOCamp_3
    CAMP_4(4),       // 对应 C++ 的 eGOCamp_4
    CAMP_5(5),       // 对应 C++ 的 eGOCamp_5
    CAMP_6(6);       // 对应 C++ 的 eGOCamp_6

    private final int code;

    GameObjectCamp(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static GameObjectCamp fromCode(int code) {
        for (GameObjectCamp camp : values()) {
            if (camp.code == code) {
                return camp;
            }
        }
        return ALL_PEACE; // 默认返回 ALL_PEACE，对齐 C++ 的 eGOCamp_AllPeace = 0
    }

}
