package com.gzc.just.play.last.war.centralserver.match.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 移植 C++ CCSMatchList_VsAI 的回归测试。
 */
@DisplayName("人机匹配列表 CCSMatchList_VsAI")
class MatchListVsAITest {

    private static SMapLogicCfg cfg3v3() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(1001);
        cfg.setSeatCount(6);
        cfg.setPlayerModel(Arrays.asList(3, 3));
        return cfg;
    }

    private static MatchListVsAI newList() {
        return new MatchListVsAI(cfg3v3());
    }

    private static MatchTeam teamOf(int playerCount) {
        // 先造队再加人，避免 addOneUser 的容量校验干扰（此处直接构造队员列表）
        MatchTeam team = new MatchTeam(EBattleMatchType.VsAI, 1001, cfg3v3());
        for (int i = 0; i < playerCount; i++) {
            assertTrue(team.addOneUser(new FakePlayer(i + 1, "P" + (i + 1))));
        }
        return team;
    }

    @Test
    @DisplayName("加入队伍：Switch(true)、累计人数、广播匹配计数")
    void addOneTeamSwitchesAndCounts() {
        MatchListVsAI list = newList();
        MatchTeam team = teamOf(3);

        assertTrue(list.addOneTeam(team));
        assertTrue(team.isInMatch(), "加入匹配列表应 Switch(true)");
        assertEquals(3, list.getUserCount());
        assertEquals(1, list.getTeams().size());

        for (FakePlayer p : playersOf(team)) {
            assertTrue(p.msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount_VALUE),
                "应以 130 广播 BattleMatcherCount");
            assertFalse(p.msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_Begin_VALUE),
                "SHALL NOT 以 0 广播 BattleMatcherCount");
        }
    }

    @Test
    @DisplayName("移除队伍：Switch(false) 并回退人数")
    void removeOneTeamSwitchesBack() {
        MatchListVsAI list = newList();
        MatchTeam team = teamOf(3);
        list.addOneTeam(team);

        assertTrue(list.removeOneTeam(team));
        assertFalse(team.isInMatch(), "移出匹配列表应 Switch(false)");
        assertEquals(0, list.getUserCount());
        assertTrue(list.getTeams().isEmpty());
    }

    @Test
    @DisplayName("人数凑满 PlayerModel[0] 时立即达成匹配并补 AI")
    void updateMatchesWhenFull() {
        MatchListVsAI list = newList();
        MatchTeam team = teamOf(3);
        list.addOneTeam(team);

        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.update();

        assertEquals(1, handler.calls, "应触发一次匹配达成");
        assertEquals(EBattleMatchType.VsAI, handler.matchType);
        assertEquals(1001, handler.mapId);
        assertEquals(1, handler.teamList.size());
        assertEquals(1, handler.teamCount, "达成时应包含 1 支队伍（回调内快照）");
        assertEquals(1, handler.teams.size());
        assertEquals(0, list.getUserCount(), "达成后剩余人数应清零");
        assertTrue(list.getTeams().isEmpty());
    }

    @Test
    @DisplayName("AI 补位表：跳过玩家阵营，为敌方补满机器人")
    void aiRobotsCoverEnemyCamp() {
        MatchListVsAI list = newList();
        list.addOneTeam(teamOf(3));

        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.update();

        Map<Integer, Integer> aiRobots = handler.aiRobots;
        assertEquals(3, aiRobots.size(), "3v3 应补 3 个机器人");
        assertEquals(Integer.valueOf(2), aiRobots.get(2));
        assertEquals(Integer.valueOf(2), aiRobots.get(4));
        assertEquals(Integer.valueOf(2), aiRobots.get(6));
    }

    @Test
    @DisplayName("人数不足时不达成，队伍留在列表中")
    void updateWaitsWhenNotFull() {
        MatchListVsAI list = newList();
        MatchTeam team = teamOf(2);
        list.addOneTeam(team);

        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.update();

        assertEquals(0, handler.calls, "人数不足不应达成");
        assertEquals(2, list.getUserCount());
        assertEquals(1, list.getTeams().size());
    }

    @Test
    @DisplayName("超重的队伍留到下一轮")
    void updateLeavesOverweightTeam() {
        MatchListVsAI list = newList();
        MatchTeam first = teamOf(2);
        MatchTeam second = teamOf(2);
        list.addOneTeam(first);
        list.addOneTeam(second);
        assertEquals(4, list.getUserCount());

        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.update();

        assertEquals(0, handler.calls, "2+2=4 超过 PlayerModel[0]=3，本轮不应达成");
        assertEquals(4, list.getUserCount());
        assertEquals(2, list.getTeams().size(), "两队都应留在列表中");
    }

    private static final class RecordingHandler implements BattleMatchedHandler {
        int calls;

        EBattleMatchType matchType;

        int mapId;

        Map<Integer, List<MatchTeam>> teamList;

        Map<Integer, Integer> aiRobots;

        /** 回调内快照：原件在回调返回后会 clear teamStart，故不能在回调外读引用 */
        int teamCount;

        List<MatchTeam> teams;

        @Override
        public void onBattleMatched(EBattleMatchType matchType, int mapId,
            Map<Integer, List<MatchTeam>> teamList, Map<Integer, Integer> aiRobots) {
            this.calls++;
            this.matchType = matchType;
            this.mapId = mapId;
            this.teamList = teamList;
            this.aiRobots = aiRobots;
            this.teamCount = teamList.containsKey(1) ? teamList.get(1).size() : 0;
            this.teams = new ArrayList<>(teamList.get(1));
        }
    }

    private static final class FakePlayer implements MatchPlayer {
        private final long userId;

        private final String nickname;

        private int teamId;

        private boolean master;

        private final UserBattleInfo battleInfo = new UserBattleInfo();

        final List<Integer> msgIds = new ArrayList<>();

        FakePlayer(long userId, String nickname) {
            this.userId = userId;
            this.nickname = nickname;
        }

        @Override
        public long getUserId() {
            return userId;
        }

        @Override
        public String getNickname() {
            return nickname;
        }

        @Override
        public int getHeadId() {
            return 1;
        }

        @Override
        public int getLevel() {
            return 5;
        }

        @Override
        public int getMatchTeamId() {
            return teamId;
        }

        @Override
        public void setMatchTeamId(int teamId) {
            this.teamId = teamId;
        }

        @Override
        public boolean isMaster() {
            return master;
        }

        @Override
        public void setMaster(boolean master) {
            this.master = master;
        }

        @Override
        public UserBattleInfo getBattleInfo() {
            return battleInfo;
        }

        @Override
        public void postMsgToGc(int msgId, byte[] payload) {
            msgIds.add(msgId);
        }
    }

    /** 取出队伍中的 FakePlayer（测试辅助） */
    private static List<FakePlayer> playersOf(MatchTeam team) {
        List<FakePlayer> result = new ArrayList<>();
        for (MatchPlayer p : team.getPlayers()) {
            result.add((FakePlayer) p);
        }
        return result;
    }
}
