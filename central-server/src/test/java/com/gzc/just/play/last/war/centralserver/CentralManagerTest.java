package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardEntry;
import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardListener;
import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardManager;
import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardType;
import com.gzc.just.play.last.war.centralserver.matchmaking.BattleMatchmaker;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchResult;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchmakerListener;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchmakingRequest;
import com.gzc.just.play.last.war.centralserver.team.Team;
import com.gzc.just.play.last.war.centralserver.team.TeamInvitation;
import com.gzc.just.play.last.war.centralserver.team.TeamListener;
import com.gzc.just.play.last.war.centralserver.team.TeamManager;

/** central 侧纯内存 Manager 的定向单测（场景 C1.1）。 */
class CentralManagerTest {

    /** 队伍创建、邀请、接受 / 拒绝、离开与监听器。 */
    @Test
    void shouldManageTeams() {
        TeamManager manager = new TeamManager();
        TeamListener listener = mock(TeamListener.class);
        manager.addListener(listener);

        Team team = manager.createTeam("alpha", 100L, "leader");
        assertNotNull(team);
        assertEquals(1, manager.getTeamCount());
        assertNotNull(manager.getTeam(team.getTeamId()));
        assertNotNull(manager.getPlayerTeam(100L));
        assertNull(manager.getTeam(999L));
        assertEquals(1, manager.getOpenTeams().size());

        TeamInvitation invitation = manager.invitePlayer(team.getTeamId(), 100L, 101L);
        assertNotNull(invitation);
        assertEquals(1, manager.getPendingInvitations(101L).size());
        assertTrue(manager.acceptInvitation(invitation.getInvitationId(), 101L));
        assertEquals(2, manager.getPlayerTeam(100L).getMemberCount());

        TeamInvitation rejected = manager.invitePlayer(team.getTeamId(), 100L, 102L);
        assertNotNull(rejected);
        assertTrue(manager.rejectInvitation(rejected.getInvitationId(), 102L));
        assertFalse(manager.acceptInvitation(999L, 999L));
        assertFalse(manager.rejectInvitation(999L, 999L));

        assertTrue(manager.leaveTeam(101L));
        assertFalse(manager.leaveTeam(999L));
        manager.removeListener(listener);
        assertEquals(1, manager.getTeamCount());
    }

    /** 排行榜积分、战绩、名次查询与监听器。 */
    @Test
    void shouldManageLeaderboards() {
        LeaderboardManager manager = new LeaderboardManager();
        LeaderboardListener listener = mock(LeaderboardListener.class);
        manager.addListener(listener);

        manager.updatePlayerScore(1L, "neo", 100L);
        manager.updatePlayerScore(2L, "other", 200L);
        manager.updateBattleResult(1L, "neo", true, 5, 2, 50L);

        assertNotNull(manager.getPlayerEntry(1L));
        assertNull(manager.getPlayerEntry(999L));
        assertEquals(2, manager.getLeaderboardSize(LeaderboardType.SCORE_RANKING));
        List<LeaderboardEntry> top = manager.getTopEntries(LeaderboardType.SCORE_RANKING, 1);
        assertEquals(1, top.size());
        assertEquals(2L, top.get(0).getPlayerId());
        assertTrue(manager.getPlayerRank(LeaderboardType.SCORE_RANKING, 1L) > 0);
        assertEquals(0, manager.getPlayerRank(LeaderboardType.SCORE_RANKING, 999L));
        manager.removeListener(listener);
    }

    /** 匹配队列的增删查、批量匹配与监听器。 */
    @Test
    void shouldMatchRequests() {
        BattleMatchmaker matchmaker = new BattleMatchmaker();
        MatchmakerListener listener = mock(MatchmakerListener.class);
        matchmaker.addListener(listener);

        MatchmakingRequest first = new MatchmakingRequest(1L, 100L, "neo", 10, 1200);
        MatchmakingRequest second = new MatchmakingRequest(2L, 101L, "other", 10, 1210);
        assertTrue(matchmaker.addRequest(first));
        assertTrue(matchmaker.addRequest(second));
        assertEquals(2, matchmaker.getQueueSize());
        assertNotNull(matchmaker.getRequest(100L));
        assertNull(matchmaker.getRequest(999L));

        List<MatchResult> results = matchmaker.performMatching();
        assertNotNull(results);
        assertEquals(1, matchmaker.getTotalMatches());
        assertTrue(matchmaker.getAverageWaitingTime() >= 0);
        // 既有实现匹配成功后不立即从 waitingQueue 移除，由清理过期请求处理。
        assertEquals(2, matchmaker.getQueueSize());

        assertTrue(matchmaker.addRequest(new MatchmakingRequest(3L, 102L, "third", 10, 1300)));
        assertTrue(matchmaker.removeRequest(102L));
        assertFalse(matchmaker.removeRequest(999L));
        matchmaker.removeListener(listener);
    }
}
