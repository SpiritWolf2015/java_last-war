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

    /**
     * 判断两个阵营是否为敌对关系
     * 注意：C++ 中可能没有这样的静态方法，这里保留原逻辑但使用新枚举值
     */
    public static boolean isEnemy(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        // ALL_PEACE（所有友方/和平）不与任何阵营敌对
        if (camp1 == ALL_PEACE || camp2 == ALL_PEACE) {
            return false;
        }
        // ALL_ENEMY（所有敌人）与所有阵营敌对（除了自己）
        if (camp1 == ALL_ENEMY || camp2 == ALL_ENEMY) {
            return true;
        }
        // 不同阵营且都不是 ALL_PEACE/ALL_ENEMY 时，视为敌对
        return camp1 != camp2;
    }

    /**
     * 判断两个阵营是否为友方关系
     * 注意：C++ 中可能没有这样的静态方法，这里保留原逻辑但使用新枚举值
     */
    public static boolean isAlly(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        // ALL_PEACE（所有友方/和平）与所有阵营为友
        if (camp1 == ALL_PEACE || camp2 == ALL_PEACE) {
            return true;
        }
        // ALL_ENEMY（所有敌人）不与任何阵营为友
        if (camp1 == ALL_ENEMY || camp2 == ALL_ENEMY) {
            return false;
        }
        // 相同阵营且都不是 ALL_PEACE/ALL_ENEMY 时，视为友方
        return camp1 == camp2;
    }
}
