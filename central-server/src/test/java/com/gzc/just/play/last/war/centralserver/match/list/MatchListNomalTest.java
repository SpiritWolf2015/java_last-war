package com.gzc.just.play.last.war.centralserver.match.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/**
 * 移植 C++ CCSMatchList_Nomal / CCSMatchRoom_Nomal 的回归测试。
 */
@DisplayName("普通匹配列表 CCSMatchList_Nomal")
class MatchListNomalTest {

    private static final long T0 = 1_700_000_000L;

    private static SMapLogicCfg cfg3v3() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(1001);
        cfg.setSeatCount(6);
        cfg.setPlayerModel(Arrays.asList(3, 3));
        return cfg;
    }

    private static MatchTeam teamOf(int playerCount) {
        MatchTeam team = new MatchTeam(EBattleMatchType.Nomal, 1001, cfg3v3());
        for (int i = 0; i < playerCount; i++) {
            assertTrue(team.addOneUser(new FakePlayer(i + 1, "P" + (i + 1))));
        }
        return team;
    }

    @Test
    @DisplayName("加入队伍会创建房间")
    void addOneTeamCreatesRoom() {
        MatchListNomal list = new MatchListNomal(cfg3v3());
        assertTrue(list.addOneTeam(teamOf(3)));
        assertEquals(1, list.getRoomList().size());
    }

    @Test
    @DisplayName("两队凑满 SeatCount 时加入同一房间的两个阵营")
    void twoTeamsFillTwoCamps() {
        MatchListNomal list = new MatchListNomal(cfg3v3());
        list.addOneTeam(teamOf(3));
        list.addOneTeam(teamOf(3));

        assertEquals(1, list.getRoomList().size(), "两队应进入同一房间");
        MatchRoomNomal room = list.getRoomList().values().iterator().next();
        assertEquals(6, room.getUserCount());
        assertEquals(1, room.getTeamMap().get(1).size());
        assertEquals(1, room.getTeamMap().get(2).size());
    }

    @Test
    @DisplayName("满员时 Update 达成匹配，且无需补 AI")
    void updateMatchesWhenFull() {
        MatchListNomal list = new MatchListNomal(cfg3v3());
        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.addOneTeam(teamOf(3));
        list.addOneTeam(teamOf(3));

        list.update();

        assertEquals(1, handler.calls);
        assertEquals(EBattleMatchType.Nomal, handler.matchType);
        assertTrue(handler.aiRobots.isEmpty(), "两阵营均满员时不应补 AI");
        assertTrue(list.getRoomList().isEmpty(), "房间结束后应从列表移除");
    }

    @Test
    @DisplayName("人数不足时暂不达成")
    void updateWaitsWhenNotFull() {
        MatchListNomal list = new MatchListNomal(cfg3v3());
        RecordingHandler handler = new RecordingHandler();
        list.setMatchedHandler(handler);
        list.addOneTeam(teamOf(3));

        list.update();

        assertEquals(0, handler.calls, "3/6 人且未到时间不应达成");
        assertEquals(1, list.getRoomList().size());
    }

    @Test
    @DisplayName("时间阶梯推进到 Finish 后达成匹配")
    void timeLadderEventuallyMatches() {
        // 时钟固定在一个远超 Finish（最多 T0+30 秒）的时间点
        MatchRoomNomal room = new MatchRoomNomal(cfg3v3(), T0, new Random(1), () -> T0 + 1000);
        RecordingHandler handler = new RecordingHandler();
        room.setMatchedHandler(handler);
        room.addOneTeam(teamOf(2));

        assertFalse(room.update(), "首次 Update 只推进一级，不应立即结束");
        for (int i = 0; i < 10 && handler.calls == 0; i++) {
            room.update();
        }

        assertEquals(1, handler.calls, "阶梯走到 Finish 后应达成");
    }

    @Test
    @DisplayName("未填满的阵营由 AI 补足")
    void aiRobotsFillEmptySlots() {
        MatchRoomNomal room = new MatchRoomNomal(cfg3v3(), T0, new Random(1), () -> T0 + 1000);
        RecordingHandler handler = new RecordingHandler();
        room.setMatchedHandler(handler);
        room.addOneTeam(teamOf(2));

        for (int i = 0; i < 10 && handler.calls == 0; i++) {
            room.update();
        }

        Map<Integer, Integer> aiRobots = handler.aiRobots;
        assertEquals(4, aiRobots.size(), "阵营1 缺 1 人、阵营2 缺 3 人，共补 4 个");
        assertEquals(Integer.valueOf(1), aiRobots.get(5), "阵营1 补位座位 5");
        assertEquals(Integer.valueOf(2), aiRobots.get(2));
        assertEquals(Integer.valueOf(2), aiRobots.get(4));
        assertEquals(Integer.valueOf(2), aiRobots.get(6));
    }

    @Test
    @DisplayName("队伍清空后房间失效并在 Update 时被移除")
    void emptyRoomIsRemoved() {
        MatchListNomal list = new MatchListNomal(cfg3v3());
        MatchTeam team = teamOf(3);
        list.addOneTeam(team);
        assertEquals(1, list.getRoomList().size());

        assertTrue(list.removeOneTeam(team));
        assertTrue(list.getRoomList().values().iterator().next().isInvalid(), "人数归零后房间应失效");

        list.update();
        assertTrue(list.getRoomList().isEmpty(), "失效房间应在 Update 时被移除");
    }

    private static final class RecordingHandler implements BattleMatchedHandler {
        int calls;

        EBattleMatchType matchType;

        int mapId;

        Map<Integer, Integer> aiRobots;

        int teamCount;

        @Override
        public void onBattleMatched(EBattleMatchType matchType, int mapId,
            Map<Integer, List<MatchTeam>> teamList, Map<Integer, Integer> aiRobots) {
            this.calls++;
            this.matchType = matchType;
            this.mapId = mapId;
            this.aiRobots = aiRobots;
            this.teamCount = teamList == null ? 0 : teamList.size();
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
}
