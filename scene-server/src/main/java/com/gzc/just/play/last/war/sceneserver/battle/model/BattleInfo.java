package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗信息类（pojo 层）。
 *
 * <p>战斗状态使用独立的 {@link BattleState} 枚举，与 C++ ESSBattleState 对齐。
 * 状态别名、派生计算与协议转换见 {@code BattleInfoService} / {@code BattleTypeService}。
 */
@Getter
@Setter
public class BattleInfo implements InBattlePojo, BattleInfoView {

    private long battleId;

    /** 默认对齐 C++ eBattleType_Free，避免临时构造的 BattleInfo 出现 null 类型。 */
    private SceneBattleType battleType = SceneBattleType.FREE;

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

    /** 每个 AI 座位的选英雄计时状态（对齐 C++ m_asBattleUserInfo 的 AI 选人计时）。 */
    private final Map<Long, AiHeroSelectState> aiHeroSelectStates = new HashMap<>();

    /** AI 选英雄随机源（对齐 C++ CSSBattle::m_Generator），只由本场 owner 线程使用。 */
    private final Random aiHeroSelectRandom = new Random();

    /** 队伍预设（某些流程会提前下发两队玩家列表）。 */
    private List<Long> team1Players = new ArrayList<>();

    private List<Long> team2Players = new ArrayList<>();

    public BattleInfo() {
    }
}
