package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 游戏对象类型枚举
 *
 * 对应C++ EGameObjectType
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@Getter
public enum GameObjectType implements InBattlePojo {
    HERO(1, "英雄"), SOLDIER(2, "士兵"), MONSTER(3, "野怪"), NPC(4, "NPC"), BUILDING(5, "建筑"), EFFECT(6, "效果"), ITEM(7,
        "物品"), AREA(8, "区域"), UNKNOWN(0, "未知");

    private final int code;      // 类型编码

    private final String name;   // 类型名称

    GameObjectType(int code, String name) {
        this.code = code;
        this.name = name;
    }
}
