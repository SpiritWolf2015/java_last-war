package com.gzc.just.play.last.war.sceneserver.battle.model;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 战斗类型枚举的协议转换与 AI 类型映射服务。
 *
 * <p>{@link BattleInfo.BattleType} 是纯数据枚举，其协议码查找、序列化与 C++ ERobotAIType
 * 映射按贫血化判据落在服务层。协议枚举值、默认值 FREE 与 AI 类型映射 SHALL 与 C++ 一致。
 */
public final class BattleTypeService implements InBattleService {

    private BattleTypeService() {
    }

    /**
     * 从协议枚举值（CSToSS.CreateBattle.BattleType）转换，未知值回退 FREE。
     *
     * @param protoValue 协议枚举值
     * @return 对应战斗类型，未知返回 FREE
     */
    public static BattleInfo.BattleType fromProto(int protoValue) {
        for (BattleInfo.BattleType type : BattleInfo.BattleType.values()) {
            if (type.getCode() == protoValue) {
                return type;
            }
        }
        return BattleInfo.BattleType.FREE;
    }

    /**
     * 从协议码转换，与 {@link #fromProto(int)} 等价，未知值回退 FREE。
     *
     * @param code 协议码
     * @return 对应战斗类型，未知返回 FREE
     */
    public static BattleInfo.BattleType fromCode(int code) {
        for (BattleInfo.BattleType type : BattleInfo.BattleType.values()) {
            if (type.getCode() == code) {
                return type;
            }
        }
        return BattleInfo.BattleType.FREE;
    }

    /**
     * 转换为协议枚举值。
     *
     * @param type 战斗类型
     * @return 协议码
     */
    public static int toProto(BattleInfo.BattleType type) {
        return type.getCode();
    }

    /**
     * 映射为 C++ ERobotAIType（SSHero.cpp ResetAI()）：Free/Room 对应 PvE(1)，
     * Match 对应 Match(2)，Guide 对应 Guide(0)。
     *
     * @param type 战斗类型
     * @return AI 类型值（0=Guide, 1=PvE, 2=Match）
     */
    public static int toRobotAiType(BattleInfo.BattleType type) {
        return switch (type) {
            case FREE, ROOM -> 1;
            case MATCH -> 2;
            case GUIDE1, GUIDE2 -> 0;
        };
    }
}
