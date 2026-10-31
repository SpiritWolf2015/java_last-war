package com.gzc.just.play.last.war.centralserver.match.list;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 人机对战匹配列表。
 *
 * 移植 C++ `CCSMatchList_VsAI`（`BattleMatcher/CMatchList_VsAI.h` 与 `src/CMatchList_VsAI.cpp`）。
 *
 * 匹配达成条件：累计人数凑满 `PlayerModel[0]`（3v3 地图即一队 3 人）后立刻开局，
 * 并由 `aiRobots` 补出敌方阵营的机器人。
 */
public class MatchListVsAI implements IMatchList {

    private static final Logger logger = LoggerFactory.getLogger(MatchListVsAI.class);

    /**
     * `GSToGC.BattleMatcherCount` 的消息 id。
     *
     * 移植说明：proto 中该 message 的注释写的是 `eMsgToGCFromGS_NotifyBattleMatherCount`，
     * 但 `GSToGC.MsgID` 枚举里**没有**定义这个常量；C++ 侧也没有 `set_msgid`，因此
     * `msg.msgid()` 取的是 proto2 optional enum 的默认值 0（`eMsgToGCFromGS_Begin`）。
     * 这里忠实保留该行为。文档 `36b-玩家生命周期时序图.md` 标注为 130，与原件不一致，
     * 已在 tasks 中记为待确认项。
     */
    private static final int BATTLE_MATCHER_COUNT_MSG_ID = GSToGC.MsgID.eMsgToGCFromGS_Begin_VALUE;

    private final SMapLogicCfg mapLogicCfg;
    private final List<MatchTeam> teams = new ArrayList<>();
    private int userCount;
    private BattleMatchedHandler matchedHandler;

    public MatchListVsAI(SMapLogicCfg mapLogicCfg) {
        if (mapLogicCfg == null || mapLogicCfg.getPlayerModel().isEmpty()) {
            throw new IllegalArgumentException("MapLogicCfg with PlayerModel is required");
        }
        this.mapLogicCfg = mapLogicCfg;
        this.userCount = 0;
    }

    public void setMatchedHandler(BattleMatchedHandler matchedHandler) {
        this.matchedHandler = matchedHandler;
    }

    @Override
    public SMapLogicCfg getMapLogicCfg() {
        return mapLogicCfg;
    }

    public int getUserCount() {
        return userCount;
    }

    public List<MatchTeam> getTeams() {
        return teams;
    }

    /** 移植 `CCSMatchList_VsAI::AddOneTeam` */
    @Override
    public boolean addOneTeam(MatchTeam team) {
        team.switchMatch(true);
        teams.add(team);
        userCount += team.getPlayerCount();
        postMatcherCount();
        return true;
    }

    /** 移植 `CCSMatchList_VsAI::RemoveOneTeam` */
    @Override
    public boolean removeOneTeam(MatchTeam team) {
        for (int i = 0; i < teams.size(); i++) {
            if (teams.get(i) == team) {
                team.switchMatch(false);
                teams.remove(i);
                userCount -= team.getPlayerCount();
                postMatcherCount();
                return true;
            }
        }
        return false;
    }

    /**
     * 移植 `CCSMatchList_VsAI::Update`：按顺序装队，凑满 `PlayerModel[0]` 即开局，
     * 剩余的留到下一轮。
     */
    @Override
    public void update() {
        List<MatchTeam> leaved = new ArrayList<>(teams);
        Map<Integer, List<MatchTeam>> teamStart = new LinkedHashMap<>();
        teamStart.put(1, new ArrayList<>());

        int curUserCount = 0;
        int virUserCount = 0;
        int maxCount = mapLogicCfg.getPlayerModel().get(0);

        int idx = 0;
        while (idx < leaved.size()) {
            MatchTeam team = leaved.get(idx);
            virUserCount += team.getPlayerCount();

            if (virUserCount > maxCount) {
                // 原件注释「超重下班电梯」：这一队等下一轮
                virUserCount = curUserCount;
                idx++;
                continue;
            }

            teamStart.get(1).add(team);
            curUserCount = virUserCount;
            leaved.remove(idx);

            if (virUserCount == maxCount) {
                Map<Integer, Integer> aiRobots = buildAiRobots();

                // 注意：与 C++ 一致，teamStart 是引用传递，回调返回后本方法会 clear 它。
                // 因此 OnBattleMached 的实现必须在回调内同步使用队伍数据，不得异步持有该引用。
                if (matchedHandler != null) {
                    matchedHandler.onBattleMatched(EBattleMatchType.VsAI, mapLogicCfg.getMapId(), teamStart, aiRobots);
                } else {
                    logger.warn("[MatchListVsAI] matched but no handler registered, mapId={}", mapLogicCfg.getMapId());
                }

                teamStart.put(1, new ArrayList<>());
                userCount -= virUserCount;
                curUserCount = 0;
                virUserCount = 0;
                idx = 0;
                postMatcherCount();
            }
        }

        teams.clear();
        teams.addAll(teamStart.get(1));
        teams.addAll(leaved);
    }

    /**
     * 构造 AI 补位表（移植 `Update` 中的 `aiRobots` 构造）：跳过第一个阵营（玩家方），
     * 为每个后续阵营按人数补机器人，座位号按 `PlayerModel.size()` 递增。
     */
    private Map<Integer, Integer> buildAiRobots() {
        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        int pos = 1;
        int campId = 1;
        int modelSize = mapLogicCfg.getPlayerModel().size();
        for (int model : mapLogicCfg.getPlayerModel()) {
            if (pos == 1) {
                ++pos;
                continue;
            }
            campId = pos;
            int count = model;
            while (count-- > 0) {
                aiRobots.put(pos, campId);
                pos += modelSize;
            }
        }
        return aiRobots;
    }

    /** 移植 `CCSMatchList_VsAI::PostMsgToAll(msg, msgid)`（此处固定为匹配计数） */
    private void postMatcherCount() {
        GSToGC.BattleMatcherCount msg = GSToGC.BattleMatcherCount.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_Begin)
                .setCount(userCount)
                .setMaxcount(mapLogicCfg.getPlayerModel().get(0))
                .build();
        postMsgToAll(BATTLE_MATCHER_COUNT_MSG_ID, msg.toByteArray());
    }

    private void postMsgToAll(int msgId, byte[] payload) {
        for (MatchTeam team : teams) {
            for (MatchPlayer player : team.getPlayers()) {
                player.postMsgToGc(msgId, payload);
            }
        }
    }
}
