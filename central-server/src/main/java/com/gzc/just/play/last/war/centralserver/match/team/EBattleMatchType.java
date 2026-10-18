package com.gzc.just.play.last.war.centralserver.match.team;

/**
 * 匹配类型。
 *
 * 移植 C++ `EBattleMatchType`（`CentralServer/CSBattleMgr/BattleMatcher/CMatchTeam.h:7`），
 * 取值与顺序必须与原件一致（客户端 `MapLoadConfig.cs` 的 `EBattleMatchType` 亦为
 * `Ai=1 / Normal=2 / Rank=3`）。
 */
public enum EBattleMatchType {
    None(0),
    /** 人机对战（己方玩家，敌方机器人） */
    VsAI(1),
    /** 普通对战 */
    Nomal(2),
    /** 天梯对战 */
    Tianti(3),
    Total(4);

    private final int value;

    EBattleMatchType(int value) {
        this.value = value;
    }

    public int getValue() {
        return value;
    }

    public static EBattleMatchType fromValue(int value) {
        for (EBattleMatchType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return None;
    }
}
