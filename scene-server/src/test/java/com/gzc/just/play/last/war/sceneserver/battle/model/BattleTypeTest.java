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
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromProto(0));
        assertEquals(BattleInfo.BattleType.ROOM, BattleInfo.BattleType.fromProto(1));
        assertEquals(BattleInfo.BattleType.MATCH, BattleInfo.BattleType.fromProto(2));
        assertEquals(BattleInfo.BattleType.GUIDE1, BattleInfo.BattleType.fromProto(3));
        assertEquals(BattleInfo.BattleType.GUIDE2, BattleInfo.BattleType.fromProto(4));
    }

    @Test
    @DisplayName("fromProto() 对未知值应返回 FREE（默认）")
    void fromProtoShouldReturnDefaultForUnknownValue() {
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromProto(99));
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromProto(-1));
    }

    @Test
    @DisplayName("toProto() 应正确返回协议枚举值")
    void toProtoShouldReturnCorrectProtoValue() {
        assertEquals(0, BattleInfo.BattleType.FREE.toProto());
        assertEquals(1, BattleInfo.BattleType.ROOM.toProto());
        assertEquals(2, BattleInfo.BattleType.MATCH.toProto());
        assertEquals(3, BattleInfo.BattleType.GUIDE1.toProto());
        assertEquals(4, BattleInfo.BattleType.GUIDE2.toProto());
    }

    @Test
    @DisplayName("toRobotAiType() 应与 C++ ERobotAIType 对齐")
    void toRobotAiTypeShouldAlignWithCppERobotAIType() {
        // C++ 逻辑（SSHero.cpp ResetAI()）：
        // - Free/Room → eRobotAIType_PvE（1）
        // - Match → eRobotAIType_Match（2）
        // - Guide → eRobotAIType_Guide（0）
        assertEquals(1, BattleInfo.BattleType.FREE.toRobotAiType(), "FREE → PvE AI (1)");
        assertEquals(1, BattleInfo.BattleType.ROOM.toRobotAiType(), "ROOM → PvE AI (1)");
        assertEquals(2, BattleInfo.BattleType.MATCH.toRobotAiType(), "MATCH → Match AI (2)");
        assertEquals(0, BattleInfo.BattleType.GUIDE1.toRobotAiType(), "GUIDE1 → Guide AI (0)");
        assertEquals(0, BattleInfo.BattleType.GUIDE2.toRobotAiType(), "GUIDE2 → Guide AI (0)");
    }

    @Test
    @DisplayName("fromCode() 应正确映射 code 值")
    void fromCodeShouldMapCodeValueCorrectly() {
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromCode(0));
        assertEquals(BattleInfo.BattleType.ROOM, BattleInfo.BattleType.fromCode(1));
        assertEquals(BattleInfo.BattleType.MATCH, BattleInfo.BattleType.fromCode(2));
        assertEquals(BattleInfo.BattleType.GUIDE1, BattleInfo.BattleType.fromCode(3));
        assertEquals(BattleInfo.BattleType.GUIDE2, BattleInfo.BattleType.fromCode(4));
    }

    @Test
    @DisplayName("fromCode() 对未知值应返回 FREE（默认）")
    void fromCodeShouldReturnDefaultForUnknownValue() {
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromCode(99));
        assertEquals(BattleInfo.BattleType.FREE, BattleInfo.BattleType.fromCode(-1));
    }
}
