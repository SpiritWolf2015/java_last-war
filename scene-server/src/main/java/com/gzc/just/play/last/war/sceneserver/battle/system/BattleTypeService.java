package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;

/**
 * 战斗类型枚举的协议转换与 AI 类型映射服务。
 *
 * <p>{@link SceneBattleType} 是纯数据枚举，其协议码查找、序列化与 C++ ERobotAIType
 * 映射按贫血化判据落在服务层。协议枚举值、默认值 FREE 与 AI 类型映射 SHALL 与 C++ 一致。
 */
public final class BattleTypeService implements InBattleService {

    /** 由编译期图构造，承接枚举查找与协议转换。 */
    @Inject
    public BattleTypeService() {
    }
    /**
     * 从协议枚举值（CSToSS.CreateBattle.BattleType）转换，未知值回退 FREE。
     *
     * @param protoValue 协议枚举值
     * @return 对应战斗类型，未知返回 FREE
     */
    public SceneBattleType fromProto(int protoValue) {
        for (SceneBattleType type : SceneBattleType.values()) {
            if (type.getCode() == protoValue) {
                return type;
            }
        }
        return SceneBattleType.FREE;
    }

    /**
     * 从协议码转换，与 {@link #fromProto(int)} 等价，未知值回退 FREE。
     *
     * @param code 协议码
     * @return 对应战斗类型，未知返回 FREE
     */
    public SceneBattleType fromCode(int code) {
        for (SceneBattleType type : SceneBattleType.values()) {
            if (type.getCode() == code) {
                return type;
            }
        }
        return SceneBattleType.FREE;
    }

    /**
     * 转换为协议枚举值。
     *
     * @param type 战斗类型
     * @return 协议码
     */
    public int toProto(SceneBattleType type) {
        return type.getCode();
    }

    /**
     * 映射为 C++ ERobotAIType（SSHero.cpp ResetAI()）：Free/Room 对应 PvE(1)，
     * Match 对应 Match(2)，Guide 对应 Guide(0)。
     *
     * @param type 战斗类型
     * @return AI 类型值（0=Guide, 1=PvE, 2=Match）
     */
    public int toRobotAiType(SceneBattleType type) {
        var switchKey = type;
        if (switchKey == SceneBattleType.FREE || switchKey == SceneBattleType.ROOM) {
            return 1;
        } else if (switchKey == SceneBattleType.MATCH) {
            return 2;
        } else if (switchKey == SceneBattleType.GUIDE1 || switchKey == SceneBattleType.GUIDE2) {
            return 0;
        }
        throw new IllegalArgumentException("Unsupported switch value: " + switchKey);
    }
}
