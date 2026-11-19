package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗信息类（pojo 层）。
 *
 * <p>战斗状态使用独立的 {@link BattleState} 枚举，与 C++ ESSBattleState 对齐。
 * 状态别名、派生计算与协议转换见 {@link BattleInfoService} / {@link BattleTypeService}。
 */
@Getter
@Setter
public class BattleInfo implements InBattlePojo {
    private long battleId;

    /** 默认对齐 C++ eBattleType_Free，避免临时构造的 BattleInfo 出现 null 类型。 */
    private BattleType battleType = BattleType.FREE;

    private BattleState battleStatus;

    /** 键：userId */
    private Map<Long, BattleUserInfo> playerInfos = new HashMap<>();

    private long startTime;

    private long endTime;

    private long heartBeatTime;

    private int maxPlayers;

    private long selectHeroDeadline;

    private long selectRuneDeadline;

    private long loadingDeadline;

    private int mapId;

    private boolean inProgressInitialized;

    private Integer winnerTeamId;

    /** 战斗取消原因（当 battleStatus = FINISHED 且战斗被取消时使用），原 C++ 中无 CANCELLED 状态。 */
    private String cancelReason;

    /** 队伍预设（某些流程会提前下发两队玩家列表）。 */
    private List<Long> team1Players = new ArrayList<>();

    private List<Long> team2Players = new ArrayList<>();

    /**
     * 战斗类型枚举。
     *
     * 对齐 C++ `EBattleType` 枚举（SSBattle.h 第119-126行）
     *
     * C++ 枚举值映射：
     * - eBattleType_Free = 0：自由战斗
     * - eBattleType_Room = 1：房间战斗
     * - eBattleType_Match = 2：匹配战斗
     * - eBattleType_Guide1 = 3：引导1战斗
     * - eBattleType_Guide2 = 4：引导2战斗
     */
    @Getter
    public enum BattleType {
        FREE(0),     // 自由战斗（对齐 C++ eBattleType_Free）
        ROOM(1),     // 房间战斗（对齐 C++ eBattleType_Room）
        MATCH(2),    // 匹配战斗（对齐 C++ eBattleType_Match）
        GUIDE1(3),   // 引导1战斗（对齐 C++ eBattleType_Guide1）
        GUIDE2(4);   // 引导2战斗（对齐 C++ eBattleType_Guide2）

        private final int code;

        BattleType(int code) {
            this.code = code;
        }
    }

    public BattleInfo() {
    }
}
