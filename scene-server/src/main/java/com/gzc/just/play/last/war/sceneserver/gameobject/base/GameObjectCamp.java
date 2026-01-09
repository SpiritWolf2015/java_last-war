package com.gzc.just.play.last.war.sceneserver.gameobject.base;

/**
 * 游戏对象阵营枚举 - 增强版，包含isEnemy方法
 */
public enum GameObjectCamp {
    NEUTRAL(0),    // 中立
    RED(1),        // 红方
    BLUE(2),       // 蓝方
    MONSTER(3)     // 怪物
    ;
    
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
        return NEUTRAL;
    }
    
    /**
     * 判断两个阵营是否为敌对关系
     */
    public static boolean isEnemy(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        if (camp1 == NEUTRAL || camp2 == NEUTRAL) {
            return false;
        }
        if (camp1 == MONSTER && camp2 != MONSTER) {
            return true;
        }
        if (camp2 == MONSTER && camp1 != MONSTER) {
            return true;
        }
        return camp1 != camp2;
    }

    /**
     * 判断两个阵营是否为友方关系
     */
    public static boolean isAlly(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        if (camp1 == NEUTRAL || camp2 == NEUTRAL) {
            return false;
        }
        // 怪物只与怪物为友
        if (camp1 == MONSTER || camp2 == MONSTER) {
            return camp1 == camp2;
        }
        return camp1 == camp2;
    }
}