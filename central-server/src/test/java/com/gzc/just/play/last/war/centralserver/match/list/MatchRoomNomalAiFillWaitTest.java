package com.gzc.just.play.last.war.centralserver.match.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Arrays;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/**
 * AI 补位等待区间可配置的回归测试（默认行为必须与 C++ 原件一致）。
 */
@DisplayName("匹配房间 AI 补位等待区间")
class MatchRoomNomalAiFillWaitTest {

    private static final long T0 = 1_700_000_000L;

    private static SMapLogicCfg cfg3v3() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(1001);
        cfg.setSeatCount(6);
        cfg.setPlayerModel(Arrays.asList(3, 3));
        return cfg;
    }

    private static MatchTeam teamOfOnePlayer() {
        MatchTeam team = new MatchTeam(EBattleMatchType.Nomal, 1001, cfg3v3());
        team.addOneUser(new TestPlayer(1L, "P1"));
        return team;
    }

    /** 反复推进房间；每次 update 只跨一档，与 C++ 一致 */
    private static boolean updateUntilMatched(MatchRoomNomal room, int maxRounds) {
        for (int i = 0; i < maxRounds; i++) {
            if (room.update()) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("配置为 1 秒时，短时间内即由 AI 补足开局")
    @SuppressWarnings("unchecked")
    void configuredWaitFillsWithAiQuickly() {
        BattleMatchedHandler handler = mock(BattleMatchedHandler.class);
        MatchRoomNomal room = new MatchRoomNomal(cfg3v3(), T0, new Random(1), () -> T0 + 2, 1, 1);
        room.setMatchedHandler(handler);
        assertTrue(room.addOneTeam(teamOfOnePlayer()));

        assertTrue(updateUntilMatched(room, 10), "等待区间为 1 秒时应很快补 AI 开局");

        ArgumentCaptor<Map<Integer, Integer>> aiRobots = ArgumentCaptor.forClass(Map.class);
        verify(handler).onBattleMatched(eq(EBattleMatchType.Nomal), eq(1001), any(), aiRobots.capture());
        assertEquals(5, aiRobots.getValue().size(), "6 座 - 1 名真人 = 5 个 AI 补位");
    }

    @Test
    @DisplayName("未配置时保持 C++ 原件行为：2 秒内不开局")
    void defaultWaitKeepsOriginalBehaviour() {
        MatchRoomNomal room = new MatchRoomNomal(cfg3v3(), T0, new Random(1), () -> T0 + 2);
        assertTrue(room.addOneTeam(teamOfOnePlayer()));

        assertFalse(updateUntilMatched(room, 10), "默认 10/30 秒区间下 2 秒不应开局");
    }

    /** 最小 MatchPlayer 实现，只关心身份信息 */
    private static final class TestPlayer implements MatchPlayer {

        private final long userId;

        private final String nickname;

        private int teamId;

        private boolean master;

        private final UserBattleInfo battleInfo = new UserBattleInfo();

        TestPlayer(long userId, String nickname) {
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
            return 0;
        }

        @Override
        public int getLevel() {
            return 1;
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
            // 测试中不关心下发内容
        }
    }

}
