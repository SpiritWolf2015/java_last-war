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
        assertEquals(BattleInfo.BattleType.FREE, battle.getBattleType(), "默认应为 FREE");
    }

    @Test
    @DisplayName("setBattleType() / getBattleType() 应正确工作")
    void setAndGetBattleTypeShouldWork() {
        BattleInfo battle = new BattleInfo();

        battle.setBattleType(BattleInfo.BattleType.ROOM);
        assertEquals(BattleInfo.BattleType.ROOM, battle.getBattleType());

        battle.setBattleType(BattleInfo.BattleType.MATCH);
        assertEquals(BattleInfo.BattleType.MATCH, battle.getBattleType());

        battle.setBattleType(BattleInfo.BattleType.GUIDE1);
        assertEquals(BattleInfo.BattleType.GUIDE1, battle.getBattleType());

        battle.setBattleType(BattleInfo.BattleType.GUIDE2);
        assertEquals(BattleInfo.BattleType.GUIDE2, battle.getBattleType());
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

        assertEquals(0, BattleInfo.BattleType.FREE.getCode(), "FREE 应对应 0");
        assertEquals(1, BattleInfo.BattleType.ROOM.getCode(), "ROOM 应对应 1");
        assertEquals(2, BattleInfo.BattleType.MATCH.getCode(), "MATCH 应对应 2");
        assertEquals(3, BattleInfo.BattleType.GUIDE1.getCode(), "GUIDE1 应对应 3");
        assertEquals(4, BattleInfo.BattleType.GUIDE2.getCode(), "GUIDE2 应对应 4");
    }

    @Test
    @DisplayName("BattleTypeService.fromProto() 应正确映射协议枚举值")
    void fromProtoShouldMapProtoValuesCorrectly() {
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromProto(0));
        assertEquals(BattleInfo.BattleType.ROOM, BattleTypeService.fromProto(1));
        assertEquals(BattleInfo.BattleType.MATCH, BattleTypeService.fromProto(2));
        assertEquals(BattleInfo.BattleType.GUIDE1, BattleTypeService.fromProto(3));
        assertEquals(BattleInfo.BattleType.GUIDE2, BattleTypeService.fromProto(4));
    }

    @Test
    @DisplayName("BattleTypeService.toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValues() {
        assertEquals(0, BattleTypeService.toProto(BattleInfo.BattleType.FREE));
        assertEquals(1, BattleTypeService.toProto(BattleInfo.BattleType.ROOM));
        assertEquals(2, BattleTypeService.toProto(BattleInfo.BattleType.MATCH));
        assertEquals(3, BattleTypeService.toProto(BattleInfo.BattleType.GUIDE1));
        assertEquals(4, BattleTypeService.toProto(BattleInfo.BattleType.GUIDE2));
    }
}
