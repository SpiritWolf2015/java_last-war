package com.gzc.just.play.last.war.sceneserver.battle.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;

/**
 * 测试 BattleInfo 的 SceneBattleType 字段（对齐 C++ EBattleType）
 */
class BattleInfoBattleTypeTest {

    @Test
    @DisplayName("BattleInfo 默认 battleType 应为 FREE")
    void defaultBattleTypeShouldBeFree() {
        BattleInfo battle = new BattleInfo();
        assertEquals(SceneBattleType.FREE, battle.getBattleType(), "默认应为 FREE");
    }

    @Test
    @DisplayName("setBattleType() / getBattleType() 应正确工作")
    void setAndGetBattleTypeShouldWork() {
        BattleInfo battle = new BattleInfo();

        battle.setBattleType(SceneBattleType.ROOM);
        assertEquals(SceneBattleType.ROOM, battle.getBattleType());

        battle.setBattleType(SceneBattleType.MATCH);
        assertEquals(SceneBattleType.MATCH, battle.getBattleType());

        battle.setBattleType(SceneBattleType.GUIDE1);
        assertEquals(SceneBattleType.GUIDE1, battle.getBattleType());

        battle.setBattleType(SceneBattleType.GUIDE2);
        assertEquals(SceneBattleType.GUIDE2, battle.getBattleType());
    }

    @Test
    @DisplayName("SceneBattleType 枚举值应与 C++ EBattleType 完全对齐")
    void battleTypeValuesShouldAlignWithCpp() {
        // C++ EBattleType 枚举值：
        // eBattleType_Free = 0
        // eBattleType_Room = 1
        // eBattleType_Match = 2
        // eBattleType_Guide1 = 3
        // eBattleType_Guide2 = 4

        assertEquals(0, SceneBattleType.FREE.getCode(), "FREE 应对应 0");
        assertEquals(1, SceneBattleType.ROOM.getCode(), "ROOM 应对应 1");
        assertEquals(2, SceneBattleType.MATCH.getCode(), "MATCH 应对应 2");
        assertEquals(3, SceneBattleType.GUIDE1.getCode(), "GUIDE1 应对应 3");
        assertEquals(4, SceneBattleType.GUIDE2.getCode(), "GUIDE2 应对应 4");
    }

    @Test
    @DisplayName("BattleTypeService.fromProto() 应正确映射协议枚举值")
    void fromProtoShouldMapProtoValuesCorrectly() {
        assertEquals(SceneBattleType.FREE, new BattleTypeService().fromProto(0));
        assertEquals(SceneBattleType.ROOM, new BattleTypeService().fromProto(1));
        assertEquals(SceneBattleType.MATCH, new BattleTypeService().fromProto(2));
        assertEquals(SceneBattleType.GUIDE1, new BattleTypeService().fromProto(3));
        assertEquals(SceneBattleType.GUIDE2, new BattleTypeService().fromProto(4));
    }

    @Test
    @DisplayName("BattleTypeService.toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValues() {
        assertEquals(0, new BattleTypeService().toProto(SceneBattleType.FREE));
        assertEquals(1, new BattleTypeService().toProto(SceneBattleType.ROOM));
        assertEquals(2, new BattleTypeService().toProto(SceneBattleType.MATCH));
        assertEquals(3, new BattleTypeService().toProto(SceneBattleType.GUIDE1));
        assertEquals(4, new BattleTypeService().toProto(SceneBattleType.GUIDE2));
    }
}
