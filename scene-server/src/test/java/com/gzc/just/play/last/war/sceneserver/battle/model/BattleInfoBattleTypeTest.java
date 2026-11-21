package com.gzc.just.play.last.war.sceneserver.battle.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 测试 BattleInfo 的 BattleType 字段（对齐 C++ EBattleType）
 */
class BattleInfoBattleTypeTest {

    @Test
    @DisplayName("BattleInfo 默认 battleType 应为 FREE")
    void defaultBattleTypeShouldBeFree() {
        BattleInfo battle = new BattleInfo();
        assertEquals(BattleType.FREE, battle.getBattleType(), "默认应为 FREE");
    }

    @Test
    @DisplayName("setBattleType() / getBattleType() 应正确工作")
    void setAndGetBattleTypeShouldWork() {
        BattleInfo battle = new BattleInfo();

        battle.setBattleType(BattleType.ROOM);
        assertEquals(BattleType.ROOM, battle.getBattleType());

        battle.setBattleType(BattleType.MATCH);
        assertEquals(BattleType.MATCH, battle.getBattleType());

        battle.setBattleType(BattleType.GUIDE1);
        assertEquals(BattleType.GUIDE1, battle.getBattleType());

        battle.setBattleType(BattleType.GUIDE2);
        assertEquals(BattleType.GUIDE2, battle.getBattleType());
    }

    @Test
    @DisplayName("BattleType 枚举值应与 C++ EBattleType 完全对齐")
    void battleTypeValuesShouldAlignWithCpp() {
        // C++ EBattleType 枚举值：
        // eBattleType_Free = 0
        // eBattleType_Room = 1
        // eBattleType_Match = 2
        // eBattleType_Guide1 = 3
        // eBattleType_Guide2 = 4

        assertEquals(0, BattleType.FREE.getCode(), "FREE 应对应 0");
        assertEquals(1, BattleType.ROOM.getCode(), "ROOM 应对应 1");
        assertEquals(2, BattleType.MATCH.getCode(), "MATCH 应对应 2");
        assertEquals(3, BattleType.GUIDE1.getCode(), "GUIDE1 应对应 3");
        assertEquals(4, BattleType.GUIDE2.getCode(), "GUIDE2 应对应 4");
    }

    @Test
    @DisplayName("BattleTypeUtils.fromProto() 应正确映射协议枚举值")
    void fromProtoShouldMapProtoValuesCorrectly() {
        assertEquals(BattleType.FREE, BattleTypeUtils.fromProto(0));
        assertEquals(BattleType.ROOM, BattleTypeUtils.fromProto(1));
        assertEquals(BattleType.MATCH, BattleTypeUtils.fromProto(2));
        assertEquals(BattleType.GUIDE1, BattleTypeUtils.fromProto(3));
        assertEquals(BattleType.GUIDE2, BattleTypeUtils.fromProto(4));
    }

    @Test
    @DisplayName("BattleTypeUtils.toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValues() {
        assertEquals(0, BattleTypeUtils.toProto(BattleType.FREE));
        assertEquals(1, BattleTypeUtils.toProto(BattleType.ROOM));
        assertEquals(2, BattleTypeUtils.toProto(BattleType.MATCH));
        assertEquals(3, BattleTypeUtils.toProto(BattleType.GUIDE1));
        assertEquals(4, BattleTypeUtils.toProto(BattleType.GUIDE2));
    }
}
