package com.gzc.just.play.last.war.sceneserver.battle.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 测试 BattleType 枚举（对齐 C++ EBattleType）
 */
class BattleTypeTest {

    @Test
    @DisplayName("枚举值应与 C++ EBattleType 完全对齐")
    void shouldAlignWithCppEBattleType() {
        assertEquals(0, BattleInfo.BattleType.FREE.getCode(), "FREE 应对应 0");
        assertEquals(1, BattleInfo.BattleType.ROOM.getCode(), "ROOM 应对应 1");
        assertEquals(2, BattleInfo.BattleType.MATCH.getCode(), "MATCH 应对应 2");
        assertEquals(3, BattleInfo.BattleType.GUIDE1.getCode(), "GUIDE1 应对应 3");
        assertEquals(4, BattleInfo.BattleType.GUIDE2.getCode(), "GUIDE2 应对应 4");
    }

    @Test
    @DisplayName("fromProto() 应正确映射协议枚举值")
    void fromProtoShouldMapProtoValueCorrectly() {
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromProto(0));
        assertEquals(BattleInfo.BattleType.ROOM, BattleTypeService.fromProto(1));
        assertEquals(BattleInfo.BattleType.MATCH, BattleTypeService.fromProto(2));
        assertEquals(BattleInfo.BattleType.GUIDE1, BattleTypeService.fromProto(3));
        assertEquals(BattleInfo.BattleType.GUIDE2, BattleTypeService.fromProto(4));
    }

    @Test
    @DisplayName("fromProto() 对未知值应返回 FREE（默认）")
    void fromProtoShouldReturnDefaultForUnknownValue() {
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromProto(99));
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromProto(-1));
    }

    @Test
    @DisplayName("toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValue() {
        assertEquals(0, BattleTypeService.toProto(BattleInfo.BattleType.FREE));
        assertEquals(1, BattleTypeService.toProto(BattleInfo.BattleType.ROOM));
        assertEquals(2, BattleTypeService.toProto(BattleInfo.BattleType.MATCH));
        assertEquals(3, BattleTypeService.toProto(BattleInfo.BattleType.GUIDE1));
        assertEquals(4, BattleTypeService.toProto(BattleInfo.BattleType.GUIDE2));
    }

    @Test
    @DisplayName("toRobotAiType() 应与 C++ ERobotAIType 对齐")
    void toRobotAiTypeShouldAlignWithCppERobotAIType() {
        // C++ 逻辑（SSHero.cpp ResetAI()）：
        // - Free/Room → eRobotAIType_PvE（1）
        // - Match → eRobotAIType_Match（2）
        // - Guide → eRobotAIType_Guide（0）
        assertEquals(1, BattleTypeService.toRobotAiType(BattleInfo.BattleType.FREE), "FREE → PvE AI (1)");
        assertEquals(1, BattleTypeService.toRobotAiType(BattleInfo.BattleType.ROOM), "ROOM → PvE AI (1)");
        assertEquals(2, BattleTypeService.toRobotAiType(BattleInfo.BattleType.MATCH), "MATCH → Match AI (2)");
        assertEquals(0, BattleTypeService.toRobotAiType(BattleInfo.BattleType.GUIDE1), "GUIDE1 → Guide AI (0)");
        assertEquals(0, BattleTypeService.toRobotAiType(BattleInfo.BattleType.GUIDE2), "GUIDE2 → Guide AI (0)");
    }

    @Test
    @DisplayName("fromCode() 应正确映射 code 值")
    void fromCodeShouldMapCodeValueCorrectly() {
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromCode(0));
        assertEquals(BattleInfo.BattleType.ROOM, BattleTypeService.fromCode(1));
        assertEquals(BattleInfo.BattleType.MATCH, BattleTypeService.fromCode(2));
        assertEquals(BattleInfo.BattleType.GUIDE1, BattleTypeService.fromCode(3));
        assertEquals(BattleInfo.BattleType.GUIDE2, BattleTypeService.fromCode(4));
    }

    @Test
    @DisplayName("fromCode() 对未知值应返回 FREE（默认）")
    void fromCodeShouldReturnDefaultForUnknownValue() {
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromCode(99));
        assertEquals(BattleInfo.BattleType.FREE, BattleTypeService.fromCode(-1));
    }
}
