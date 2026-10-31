package com.gzc.just.play.last.war.centralserver.match.mgr;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig;
import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.list.BattleMatchedHandler;
import com.gzc.just.play.last.war.centralserver.match.list.IMatchList;
import com.gzc.just.play.last.war.centralserver.match.list.MatchListNomal;
import com.gzc.just.play.last.war.centralserver.match.list.MatchListVsAI;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/**
 * 匹配管理器。
 *
 * 移植 C++ `CCSMatchMgr`（`BattleMatcher/CMatchMgr.h` 与 `src/CMatchMgr.cpp`）：
 * 持有 `mAllMatchList[eMatchType][mapId]`（每种匹配类型每个地图一份 `ICSMatchList`）与
 * `mAllTeamMap`（teamId → 队伍）。
 *
 * 与 C++ 一致：建队 / 入队 / 退出的准入判据读玩家战斗状态
 * `UserBattleInfo`（`GetBattleType() / GetBattleState()`），见 `userCreateTeam` /
 * `userAddTeam` / `userRemoveTeam`。
 */
@Component("matchMgr")
public class MatchMgr {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchMgr.class);

    /** 对应 C++ `TeamStartMatch` 的返回码 */
    public enum TeamStartMatchResult {
        OK,
        NO_TEAM,
        /** 有队员已停止匹配（C++ `eEC_MatchTeamateStoped`） */
        TEAMMATE_STOPPED,
        /** 队伍已在匹配中或不可匹配（C++ `IsCanMatch()==false`） */
        NOT_MATCHABLE,
        UNSUPPORTED_MATCH_TYPE,
        UNKNOWN_ERROR
    }

    private final MapLogicCfgManager cfgManager;
    /** AI 补位等待区间下界（秒），透传给 Nomal 匹配房间 */
    private final int aiFillWaitMinSeconds;
    /** AI 补位等待区间上界（秒），透传给 Nomal 匹配房间 */
    private final int aiFillWaitMaxSeconds;
    private final Map<EBattleMatchType, Map<Integer, IMatchList>> allMatchList = new EnumMap<>(EBattleMatchType.class);
    private final Map<Integer, MatchTeam> allTeamMap = new LinkedHashMap<>();
    private BattleMatchedHandler matchedHandler;

    @Autowired
    public MatchMgr(MapLogicCfgManager cfgManager, MatchAiFillWaitConfig aiFillWaitConfig) {
        this(cfgManager,
                aiFillWaitConfig == null ? MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS : aiFillWaitConfig.getMinSeconds(),
                aiFillWaitConfig == null ? MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS : aiFillWaitConfig.getMaxSeconds());
    }

    /** 兼容构造：沿用 C++ 原件的等待区间 10/30 秒 */
    public MatchMgr(MapLogicCfgManager cfgManager) {
        this(cfgManager, MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS, MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS);
    }

    public MatchMgr(MapLogicCfgManager cfgManager, int aiFillWaitMinSeconds, int aiFillWaitMaxSeconds) {
        this.cfgManager = cfgManager;
        this.aiFillWaitMinSeconds = aiFillWaitMinSeconds;
        this.aiFillWaitMaxSeconds = aiFillWaitMaxSeconds;
    }

    public void setMatchedHandler(BattleMatchedHandler matchedHandler) {
        this.matchedHandler = matchedHandler;
    }

    public Map<Integer, MatchTeam> getAllTeamMap() {
        return allTeamMap;
    }

    /**
     * 创建队伍（移植 `UserCreateTeam`）：新建队伍后立刻把创建者加入，并下发 222/223。
     *
     * @return 新建的队伍；加入失败返回 null（C++ 中此处为 Assert）
     */
    public MatchTeam userCreateTeam(MatchPlayer player, EBattleMatchType matchType, int mapId) {
        // C++ CMatchMgr.cpp:28 UserCreateTeam：Assert(GetBattleType()==eBattleType_Free)
        if (player.getBattleInfo().getBattleType() != BattleType.Free) {
            LOGGER.warn("[MatchMgr] userId={} battleType={} not Free, reject create team",
                    player.getUserId(), player.getBattleInfo().getBattleType());
            return null;
        }
        SMapLogicCfg cfg = cfgManager.getMapLogicCfg(mapId);
        if (cfg == null) {
            LOGGER.warn("[MatchMgr] cannot create team: no MapLogicCfg for mapId={}", mapId);
            return null;
        }
        MatchTeam team = new MatchTeam(matchType, mapId, cfg);
        allTeamMap.put(team.getTeamId(), team);
        if (!team.addOneUser(player)) {
            allTeamMap.remove(team.getTeamId());
            LOGGER.warn("[MatchMgr] addOneUser failed after create team, teamId={} mapId={}", team.getTeamId(), mapId);
            return null;
        }
        LOGGER.info("[MatchMgr] teamId={} created by userId={}, type={} mapId={}",
                team.getTeamId(), player.getUserId(), matchType, mapId);
        return team;
    }

    /** 加入他人的队伍（移植 `UserAddTeam`） */
    public boolean userAddTeam(MatchPlayer player, MatchPlayer leader) {
        // C++ CMatchMgr.cpp:38 UserAddTeam：Assert(GetBattleType()==eBattleType_Free)
        if (player.getBattleInfo().getBattleType() != BattleType.Free) {
            LOGGER.warn("[MatchMgr] userId={} battleType={} not Free, reject add team",
                    player.getUserId(), player.getBattleInfo().getBattleType());
            return false;
        }
        MatchTeam team = allTeamMap.get(leader.getMatchTeamId());
        if (team == null) {
            return false;
        }
        if (team.getLeader() != leader) {
            return false;
        }
        return team.addOneUser(player);
    }

    /** 移植 `IsUserTeamInMatch` */
    public boolean isUserTeamInMatch(MatchPlayer player) {
        if (player.getMatchTeamId() == 0) {
            return false;
        }
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        return team != null && team.isInMatch();
    }

    /**
     * 退出/解散队伍（移植 `UserRemoveTeam`）：队长解散，非队长退出。
     *
     * C++ 校验 `BattleType==Match && BattleState==Wait`（`CMatchMgr.cpp:57-58`），
     * 二者不满足即拒绝。
     */
    public boolean userRemoveTeam(MatchPlayer player) {
        UserBattleInfo battleInfo = player.getBattleInfo();
        if (battleInfo.getBattleType() != BattleType.Match || battleInfo.getBattleState() != BattleState.Wait) {
            LOGGER.warn("[MatchMgr] userId={} battleType={} battleState={}, reject remove team",
                    player.getUserId(), battleInfo.getBattleType(), battleInfo.getBattleState());
            return false;
        }
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        if (team == null) {
            return false;
        }
        // C++ 不在 UserRemoveTeam 里判断 mInMatch：Dissolve / RemoveOneUser 自行拒绝
        if (player.isMaster()) {
            if (team.dissolve(player)) {
                allTeamMap.remove(team.getTeamId());
                // C++ 在 Dissolve 后 delete 队伍，析构函数对每位队员 Clear(33)
                team.clearPlayersOnDestroy();
                LOGGER.info("[MatchMgr] teamId={} dissolved by master userId={}", team.getTeamId(), player.getUserId());
                return true;
            }
            return false;
        }
        return team.removeOneUser(player);
    }

    /**
     * 开始匹配（移植 `TeamStartMatch`）：按队伍的匹配类型与地图取/创建对应列表并加入。
     */
    public TeamStartMatchResult teamStartMatch(MatchPlayer player) {
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        if (team == null) {
            return TeamStartMatchResult.NO_TEAM;
        }
        if (!team.getStoppedPlayers().isEmpty()) {
            return TeamStartMatchResult.TEAMMATE_STOPPED;
        }
        if (!team.isCanMatch()) {
            return TeamStartMatchResult.NOT_MATCHABLE;
        }
        IMatchList list = getOrCreateList(team.getMatchType(), team.getMapId());
        if (list == null) {
            return TeamStartMatchResult.UNSUPPORTED_MATCH_TYPE;
        }
        boolean ok = list.addOneTeam(team);
        team.setStartTime(System.currentTimeMillis());
        LOGGER.info("[MatchMgr] teamId={} start match, type={} mapId={} result={}",
                team.getTeamId(), team.getMatchType(), team.getMapId(), ok);
        return ok ? TeamStartMatchResult.OK : TeamStartMatchResult.UNKNOWN_ERROR;
    }

    /** 停止匹配（移植 `TeamStopMatch`） */
    public boolean teamStopMatch(MatchPlayer player) {
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        if (team == null) {
            return false;
        }
        if (!team.isInMatch()) {
            return false;
        }
        IMatchList list = getOrCreateList(team.getMatchType(), team.getMapId());
        return list != null && list.removeOneTeam(team);
    }

    /** 移植 `UserStopTeam`：标记该玩家已停止匹配 */
    public void userStopTeam(MatchPlayer player) {
        if (player.getMatchTeamId() == 0) {
            return;
        }
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        if (team == null) {
            return;
        }
        team.stop(player);
    }

    /** 移植 `PushDataOnlinePlayer` */
    public boolean pushDataOnlinePlayer(MatchPlayer player) {
        if (player.getMatchTeamId() == 0) {
            return false;
        }
        MatchTeam team = allTeamMap.get(player.getMatchTeamId());
        return team != null && team.pushDataOnlinePlayer(player);
    }

    /**
     * 移植 `CCSMatchMgr::Update`：遍历所有匹配类型、所有地图的列表推进匹配判定。
     * 由调度器周期驱动（阶段 4）。
     */
    public void update() {
        for (Map<Integer, IMatchList> byMapId : allMatchList.values()) {
            for (IMatchList list : byMapId.values()) {
                list.update();
            }
        }
    }

    private IMatchList getOrCreateList(EBattleMatchType matchType, int mapId) {
        Map<Integer, IMatchList> byMapId = allMatchList.computeIfAbsent(matchType, k -> new LinkedHashMap<>());
        IMatchList list = byMapId.get(mapId);
        if (list != null) {
            return list;
        }
        SMapLogicCfg cfg = cfgManager.getMapLogicCfg(mapId);
        if (cfg == null) {
            LOGGER.warn("[MatchMgr] no MapLogicCfg for mapId={}, cannot create match list", mapId);
            return null;
        }
        IMatchList created;
        switch (matchType) {
            case VsAI:
                created = new MatchListVsAI(cfg);
                break;
            case Nomal:
                created = new MatchListNomal(cfg, aiFillWaitMinSeconds, aiFillWaitMaxSeconds);
                break;
            default:
                // Tianti 未在本次移植范围内
                LOGGER.warn("[MatchMgr] unsupported match type {} for mapId={}", matchType, mapId);
                return null;
        }
        if (created instanceof MatchListVsAI vsAi) {
            vsAi.setMatchedHandler(matchedHandler);
        } else if (created instanceof MatchListNomal nomal) {
            nomal.setMatchedHandler(matchedHandler);
        }
        byMapId.put(mapId, created);
        LOGGER.info("[MatchMgr] created match list type={} mapId={}", matchType, mapId);
        return created;
    }
}
