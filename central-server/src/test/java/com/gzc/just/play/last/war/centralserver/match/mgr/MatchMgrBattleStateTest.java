package com.gzc.just.play.last.war.centralserver.match.mgr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/**
 * 匹配链路以 {@link UserBattleInfo} 为判据的回归测试
 * （对应 C++ `CMatchMgr.cpp:28/38/57-58` 与 `CMatchTeam.cpp:80/105/127`）。
 */
@DisplayName("匹配链路的战斗状态判据")
class MatchMgrBattleStateTest {

    private static final int MAP_ID = 1002;

    private static MatchMgr newMatchMgr() {
        MapLogicCfgManager cfgManager = new MapLogicCfgManager();
        cfgManager.loadMapLogicCfg();
        return new MatchMgr(cfgManager);
    }

    @Test
    @DisplayName("建队后进入 Match + Wait，重复建队被拒绝")
    void createTeamSwitchesToMatchWaitAndBlocksSecondCreate() {
        MatchMgr mgr = newMatchMgr();
        TestPlayer player = new TestPlayer(1L);

        MatchTeam team = mgr.userCreateTeam(player, EBattleMatchType.Nomal, MAP_ID);
        assertNotNull(team);
        assertEquals(BattleType.Match, player.getBattleInfo().getBattleType());
        assertEquals(BattleState.Wait, player.getBattleInfo().getBattleState());

        assertNull(mgr.userCreateTeam(player, EBattleMatchType.Nomal, MAP_ID), "非 Free 玩家不得再次建队");
        assertEquals(1, mgr.getAllTeamMap().size());
    }

    @Test
    @DisplayName("非 Free 玩家建队 / 入队被拒绝")
    void nonFreePlayerCannotCreateOrAddTeam() {
        MatchMgr mgr = newMatchMgr();
        TestPlayer leader = new TestPlayer(1L);
        assertNotNull(mgr.userCreateTeam(leader, EBattleMatchType.Nomal, MAP_ID));

        TestPlayer joiner = new TestPlayer(2L);
        joiner.getBattleInfo().changeTypeWithState(BattleType.Guide1);

        assertNull(mgr.userCreateTeam(joiner, EBattleMatchType.Nomal, MAP_ID));
        assertFalse(mgr.userAddTeam(joiner, leader));
        assertEquals(BattleType.Guide1, joiner.getBattleInfo().getBattleType());
        assertEquals(1, mgr.getAllTeamMap().values().iterator().next().getPlayerCount());
    }

    @Test
    @DisplayName("Free 玩家可入队并入队后变 Match + Wait")
    void freePlayerCanAddTeam() {
        MatchMgr mgr = newMatchMgr();
        TestPlayer leader = new TestPlayer(1L);
        MatchTeam team = mgr.userCreateTeam(leader, EBattleMatchType.Nomal, MAP_ID);
        assertNotNull(team);

        TestPlayer joiner = new TestPlayer(2L);
        assertTrue(mgr.userAddTeam(joiner, leader));
        assertEquals(BattleType.Match, joiner.getBattleInfo().getBattleType());
        assertEquals(BattleState.Wait, joiner.getBattleInfo().getBattleState());
        assertEquals(2, team.getPlayerCount());
    }

    @Test
    @DisplayName("非 Match + Wait 的退出请求被拒绝")
    void removeTeamRejectedUnlessMatchWait() {
        MatchMgr mgr = newMatchMgr();
        TestPlayer leader = new TestPlayer(1L);
        assertNotNull(mgr.userCreateTeam(leader, EBattleMatchType.Nomal, MAP_ID));

        // 已建队但状态被改写为 Async（跨服消息往返中）
        leader.getBattleInfo().changeState(BattleState.Async);
        assertFalse(mgr.userRemoveTeam(leader));

        leader.getBattleInfo().clear(0);
        assertFalse(mgr.userRemoveTeam(leader), "Free/Free 玩家不得退出队伍");
        assertEquals(1, mgr.getAllTeamMap().size());
    }

    @Test
    @DisplayName("队员退出后回到 Free，队长解散后全员回到 Free")
    void removeTeamClearsBattleInfo() {
        MatchMgr mgr = newMatchMgr();
        TestPlayer leader = new TestPlayer(1L);
        MatchTeam team = mgr.userCreateTeam(leader, EBattleMatchType.Nomal, MAP_ID);
        assertNotNull(team);

        TestPlayer member = new TestPlayer(2L);
        assertTrue(mgr.userAddTeam(member, leader));

        assertTrue(mgr.userRemoveTeam(member));
        assertEquals(BattleType.Free, member.getBattleInfo().getBattleType());
        assertEquals(BattleState.Free, member.getBattleInfo().getBattleState());

        assertTrue(mgr.userRemoveTeam(leader));
        assertEquals(BattleType.Free, leader.getBattleInfo().getBattleType());
        assertEquals(BattleState.Free, leader.getBattleInfo().getBattleState());
        assertTrue(mgr.getAllTeamMap().isEmpty());
    }

    /** 最小 MatchPlayer 实现：只承载身份与战斗状态 */
    private static final class TestPlayer implements MatchPlayer {

        private final long userId;

        private final UserBattleInfo battleInfo = new UserBattleInfo();

        private int teamId;

        private boolean master;

        TestPlayer(long userId) {
            this.userId = userId;
        }

        @Override
        public long getUserId() {
            return userId;
        }

        @Override
        public String getNickname() {
            return "P" + userId;
        }

        @Override
        public int getHeadId() {
            return 1;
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
        public UserBattleInfo getBattleInfo() {
            return battleInfo;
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
        public void postMsgToGc(int msgId, byte[] payload) {
        }
    }
}
