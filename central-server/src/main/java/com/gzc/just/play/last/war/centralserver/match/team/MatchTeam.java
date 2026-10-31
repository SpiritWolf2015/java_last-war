package com.gzc.just.play.last.war.centralserver.match.team;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 匹配队伍。
 *
 * 移植 C++ `CCSMatchTeam`（`BattleMatcher/CMatchTeam.h` 与 `src/CMatchTeam.cpp`）：
 * 负责队员增删、队长标记、容量校验，以及 `NotifyMatchTeamBaseInfo`(222) /
 * `NotifyMatchTeamPlayerInfo`(223) / `NotifyMatchTeamSwitch`(224) 的下发。
 *
 * 与原件一致：`PlayerModel` 是「每队人数」的候选列表，只要当前人数小于其中任一项
 * 即可加入（3v3 的 `PlayerModel=[3,3]` 表示一队最多 3 人，两队组成 `SeatCount=6` 的战斗）。
 */
public class MatchTeam {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchTeam.class);

    /** 对应 C++ `CCSMatchTeam` 构造函数里的 `static UINT32 sTeamId` */
    private static final AtomicInteger TEAM_ID_SEQ = new AtomicInteger(0);

    private final SMapLogicCfg mapLogicCfg;
    private final List<MatchPlayer> players = new ArrayList<>();
    private final EBattleMatchType matchType;
    private final int mapId;
    private final int teamId;
    private boolean inMatch;
    private final Map<Long, Boolean> stoppedPlayers = new ConcurrentHashMap<>();
    private long startTime;

    public MatchTeam(EBattleMatchType matchType, int mapId, SMapLogicCfg mapLogicCfg) {
        if (mapLogicCfg == null) {
            throw new IllegalArgumentException("MapLogicCfg is required for match team, mapId=" + mapId);
        }
        if (matchType == null || matchType == EBattleMatchType.None || matchType == EBattleMatchType.Total) {
            throw new IllegalArgumentException("Invalid match type: " + matchType);
        }
        this.teamId = TEAM_ID_SEQ.incrementAndGet();
        this.matchType = matchType;
        this.mapId = mapId;
        this.mapLogicCfg = mapLogicCfg;
        this.inMatch = false;
        this.startTime = System.currentTimeMillis();
    }

    /** 对应 C++ `GetLeader() { return mVPlayer.size()>0?mVPlayer[0]:NULL; }` */
    public MatchPlayer getLeader() {
        return players.isEmpty() ? null : players.get(0);
    }

    /** 对应 C++ `GetPlayerCount()` */
    public int getPlayerCount() {
        return players.size();
    }

    /** 对应 C++ `IsCanMatch() { return mInMatch==false && mStopedPlayer.size()==0; }` */
    public boolean isCanMatch() {
        return !inMatch && stoppedPlayers.isEmpty();
    }

    public boolean isInMatch() {
        return inMatch;
    }

    public int getTeamId() {
        return teamId;
    }

    public EBattleMatchType getMatchType() {
        return matchType;
    }

    public int getMapId() {
        return mapId;
    }

    public List<MatchPlayer> getPlayers() {
        return players;
    }

    /** 已停止匹配的玩家（C++ 的 mStopedPlayer） */
    public Map<Long, Boolean> getStoppedPlayers() {
        return stoppedPlayers;
    }

    /** 对应 C++ 的 mStartTime（开始匹配的时间） */
    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getStartTime() {
        return startTime;
    }

    /**
     * 加入队员（移植 `CCSMatchTeam::AddOneUser`）。
     *
     * 顺序与原件一致：容量校验 → 222 → 223（自己）→ 与已有队员互播 → 加入列表 →
     * 首人设为队长。
     */
    public boolean addOneUser(MatchPlayer player) {
        if (inMatch) {
            return false;
        }
        if (!canAcceptMorePlayer()) {
            return false;
        }

        // 222：队伍基本信息
        GSToGC.NotifyMatchTeamBaseInfo baseInfo = GSToGC.NotifyMatchTeamBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo)
                .setTeamid(teamId)
                .setMatchtype(matchType.getValue())
                .setMapid(mapId)
                .build();
        player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE, baseInfo.toByteArray());

        // 223：自己的信息，postion 为加入前的队伍人数
        GSToGC.NotifyMatchTeamPlayerInfo myInfo = buildPlayerInfo(players.size(), player.getNickname(),
                player.getHeadId(), player.getLevel());

        // 与已有队员互播
        int pos = 0;
        for (MatchPlayer other : players) {
            GSToGC.NotifyMatchTeamPlayerInfo otherInfo = buildPlayerInfo(pos, other.getNickname(),
                    other.getHeadId(), other.getLevel());
            player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE, otherInfo.toByteArray());
            other.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE, myInfo.toByteArray());
            pos++;
        }
        player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE, myInfo.toByteArray());

        players.add(player);
        player.setMatchTeamId(teamId);
        if (players.size() == 1) {
            player.setMaster(true);
        }
        // C++ CMatchTeam.cpp:80 AddOneUser 末尾
        player.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        return true;
    }

    /**
     * 移除队员（移植 `CCSMatchTeam::RemoveOneUser`）。
     *
     * 原件在此处只设置 `postion / nickname / headid=0`（不带 `userlevel / isinsert`），
     * 这里保持一致。
     */
    public boolean removeOneUser(MatchPlayer player) {
        if (inMatch) {
            return false;
        }
        int pos = 0;
        for (int i = 0; i < players.size(); i++, pos++) {
            if (players.get(i) == player) {
                GSToGC.NotifyMatchTeamBaseInfo cleared = buildClearedBaseInfo();
                player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE, cleared.toByteArray());
                player.setMatchTeamId(0);
                players.remove(i);

                GSToGC.NotifyMatchTeamPlayerInfo removedInfo = GSToGC.NotifyMatchTeamPlayerInfo.newBuilder()
                        .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo)
                        .setPostion(pos)
                        .setNickname(player.getNickname())
                        .setHeadid(0)
                        .build();
                for (MatchPlayer remain : players) {
                    remain.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE,
                            removedInfo.toByteArray());
                }
                // C++ CMatchTeam.cpp:105 RemoveOneUser：队员退出
                player.getBattleInfo().clear(11);
                stoppedPlayers.remove(player.getUserId());
                return true;
            }
        }
        return false;
    }

    /**
     * 解散队伍（移植 `CCSMatchTeam::Dissolve`）：向每位队员下发 `teamid=0` 的 222。
     */
    public boolean dissolve(MatchPlayer leader) {
        if (inMatch) {
            return false;
        }
        if (leader != null && !leader.isMaster()) {
            LOGGER.warn("[MatchTeam] teamId={} dissolve rejected: requester is not master", teamId);
            return false;
        }
        GSToGC.NotifyMatchTeamBaseInfo cleared = buildClearedBaseInfo();
        for (MatchPlayer player : players) {
            player.setMatchTeamId(0);
            player.setMaster(false);
            player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE, cleared.toByteArray());
            // C++ CMatchTeam.cpp:127 Dissolve：队长解散
            player.getBattleInfo().clear(22);
            stoppedPlayers.remove(player.getUserId());
        }
        return true;
    }

    /**
     * 队伍作废时清理队员战斗状态。
     *
     * 移植 C++ `CCSMatchTeam::~CCSMatchTeam`（`CMatchTeam.cpp:28-42`）：析构函数对
     * `mVPlayer` 中的每位队员 `Clear(33)`。Java 没有析构，由 `MatchMgr` 在把队伍移出
     * `mAllTeamMap` 后显式调用。
     */
    public void clearPlayersOnDestroy() {
        for (MatchPlayer player : players) {
            player.getBattleInfo().clear(33);
        }
    }

    /**
     * 匹配开关（移植 `CCSMatchTeam::Switch`）：向每位队员下发 `NotifyMatchTeamSwitch`(224)。
     */
    public void switchMatch(boolean isMatch) {
        this.inMatch = isMatch;
        GSToGC.NotifyMatchTeamSwitch switchMsg = GSToGC.NotifyMatchTeamSwitch.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamSwitch)
                .setStartflag(isMatch)
                .build();
        for (MatchPlayer player : players) {
            player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamSwitch_VALUE, switchMsg.toByteArray());
        }
    }

    /** 对应 C++ `Stop()`：标记某玩家已停止匹配 */
    public void stop(MatchPlayer player) {
        stoppedPlayers.put(player.getUserId(), true);
    }

    /**
     * 上线补推（移植 `CCSMatchTeam::PushDataOnlinePlayer`）：仅对已标记停止的玩家补发
     * 222 与全体队员的 223。
     */
    public boolean pushDataOnlinePlayer(MatchPlayer player) {
        if (stoppedPlayers.remove(player.getUserId()) == null) {
            return false;
        }

        GSToGC.NotifyMatchTeamBaseInfo baseInfo = GSToGC.NotifyMatchTeamBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo)
                .setTeamid(teamId)
                .setMatchtype(matchType.getValue())
                .setMapid(mapId)
                .build();
        player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE, baseInfo.toByteArray());

        int pos = 0;
        for (MatchPlayer member : players) {
            GSToGC.NotifyMatchTeamPlayerInfo info = buildPlayerInfo(pos, member.getNickname(),
                    member.getHeadId(), member.getLevel());
            player.postMsgToGc(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE, info.toByteArray());
            pos++;
        }
        return true;
    }

    /**
     * 容量校验（移植 `AddOneUser` 开头）：只要当前人数小于 `PlayerModel` 中任一项即可加入。
     */
    private boolean canAcceptMorePlayer() {
        for (int capacity : mapLogicCfg.getPlayerModel()) {
            if (players.size() < capacity) {
                return true;
            }
        }
        return false;
    }

    private GSToGC.NotifyMatchTeamBaseInfo buildClearedBaseInfo() {
        return GSToGC.NotifyMatchTeamBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo)
                .setTeamid(0)
                .setMatchtype(EBattleMatchType.None.getValue())
                .setMapid(0)
                .build();
    }

    private GSToGC.NotifyMatchTeamPlayerInfo buildPlayerInfo(int position, String nickname, int headId, int level) {
        return GSToGC.NotifyMatchTeamPlayerInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo)
                .setPostion(position)
                .setNickname(nickname == null ? "" : nickname)
                .setHeadid(headId)
                .setUserlevel(level)
                // proto 字段名为 isInsert，Java setter 为 setIsInsert（C++ 侧对应 set_isinsert）
                .setIsInsert(true)
                .build();
    }
}
