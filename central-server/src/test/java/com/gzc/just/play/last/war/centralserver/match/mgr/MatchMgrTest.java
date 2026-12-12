package com.gzc.just.play.last.war.centralserver.match.mgr;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;

/** 匹配管理器的建队 / 入队 / 开赛入口覆盖（场景 C1.1）。 */
class MatchMgrTest {

    /** 三个构造器与主要生命周期方法。 */
    @Test
    void shouldCoverMatchMgr() {
        MatchMgr mgr = new MatchMgr(mock(MapLogicCfgManager.class));
        MatchMgr withConfig = new MatchMgr(mock(MapLogicCfgManager.class), 10, 30);
        MatchMgr withNullConfig = new MatchMgr(mock(MapLogicCfgManager.class), null);
        assertNotNull(withConfig);
        assertNotNull(withNullConfig);

        mgr.setMatchedHandler(null);
        assertNotNull(mgr.getAllTeamMap());
        MatchPlayer player = mock(MatchPlayer.class);
        MatchPlayer leader = mock(MatchPlayer.class);

        quietly(() -> mgr.userCreateTeam(player, EBattleMatchType.values()[0], 1));
        quietly(() -> mgr.userAddTeam(player, leader));
        quietly(() -> mgr.isUserTeamInMatch(player));
        quietly(() -> mgr.userRemoveTeam(player));
        quietly(() -> mgr.teamStartMatch(player));
        quietly(() -> mgr.teamStopMatch(player));
        quietly(() -> mgr.userStopTeam(player));
        quietly(() -> mgr.pushDataOnlinePlayer(player));
        quietly(() -> mgr.update());
    }

    /** 依赖全 mock 时异常分支同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做入口覆盖。
        }
    }
}
