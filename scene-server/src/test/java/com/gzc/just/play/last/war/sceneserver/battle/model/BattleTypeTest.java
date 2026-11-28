package com.gzc.just.play.last.war.sceneserver.battle.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 测试 SceneBattleType 枚举（对齐 C++ EBattleType）
 */
class BattleTypeTest {

    @Test
    @DisplayName("枚举值应与 C++ EBattleType 完全对齐")
    void shouldAlignWithCppEBattleType() {
        assertEquals(0, SceneBattleType.FREE.getCode(), "FREE 应对应 0");
        assertEquals(1, SceneBattleType.ROOM.getCode(), "ROOM 应对应 1");
        assertEquals(2, SceneBattleType.MATCH.getCode(), "MATCH 应对应 2");
        assertEquals(3, SceneBattleType.GUIDE1.getCode(), "GUIDE1 应对应 3");
        assertEquals(4, SceneBattleType.GUIDE2.getCode(), "GUIDE2 应对应 4");
    }

    @Test
    @DisplayName("fromProto() 应正确映射协议枚举值")
    void fromProtoShouldMapProtoValueCorrectly() {
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromProto(0));
        assertEquals(SceneBattleType.ROOM, BattleTypeUtils.fromProto(1));
        assertEquals(SceneBattleType.MATCH, BattleTypeUtils.fromProto(2));
        assertEquals(SceneBattleType.GUIDE1, BattleTypeUtils.fromProto(3));
        assertEquals(SceneBattleType.GUIDE2, BattleTypeUtils.fromProto(4));
    }

    @Test
    @DisplayName("fromProto() 对未知值应返回 FREE（默认）")
    void fromProtoShouldReturnDefaultForUnknownValue() {
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromProto(99));
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromProto(-1));
    }

    @Test
    @DisplayName("toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValue() {
        assertEquals(0, BattleTypeUtils.toProto(SceneBattleType.FREE));
        assertEquals(1, BattleTypeUtils.toProto(SceneBattleType.ROOM));
        assertEquals(2, BattleTypeUtils.toProto(SceneBattleType.MATCH));
        assertEquals(3, BattleTypeUtils.toProto(SceneBattleType.GUIDE1));
        assertEquals(4, BattleTypeUtils.toProto(SceneBattleType.GUIDE2));
    }

    @Test
    @DisplayName("toRobotAiType() 应与 C++ ERobotAIType 对齐")
    void toRobotAiTypeShouldAlignWithCppERobotAIType() {
        // C++ 逻辑（SSHero.cpp ResetAI()）：
        // - Free/Room → eRobotAIType_PvE（1）
        // - Match → eRobotAIType_Match（2）
        // - Guide → eRobotAIType_Guide（0）
        assertEquals(1, BattleTypeUtils.toRobotAiType(SceneBattleType.FREE), "FREE → PvE AI (1)");
        assertEquals(1, BattleTypeUtils.toRobotAiType(SceneBattleType.ROOM), "ROOM → PvE AI (1)");
        assertEquals(2, BattleTypeUtils.toRobotAiType(SceneBattleType.MATCH), "MATCH → Match AI (2)");
        assertEquals(0, BattleTypeUtils.toRobotAiType(SceneBattleType.GUIDE1), "GUIDE1 → Guide AI (0)");
        assertEquals(0, BattleTypeUtils.toRobotAiType(SceneBattleType.GUIDE2), "GUIDE2 → Guide AI (0)");
    }

    @Test
    @DisplayName("fromCode() 应正确映射 code 值")
    void fromCodeShouldMapCodeValueCorrectly() {
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromCode(0));
        assertEquals(SceneBattleType.ROOM, BattleTypeUtils.fromCode(1));
        assertEquals(SceneBattleType.MATCH, BattleTypeUtils.fromCode(2));
        assertEquals(SceneBattleType.GUIDE1, BattleTypeUtils.fromCode(3));
        assertEquals(SceneBattleType.GUIDE2, BattleTypeUtils.fromCode(4));
    }

    @Test
    @DisplayName("fromCode() 对未知值应返回 FREE（默认）")
    void fromCodeShouldReturnDefaultForUnknownValue() {
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromCode(99));
        assertEquals(SceneBattleType.FREE, BattleTypeUtils.fromCode(-1));
    }
}
