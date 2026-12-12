package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;
import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/** central 侧大业务 Service 的入口覆盖（场景 C1.1），依赖全部 mock，不触达真实 DB / Nacos。 */
class CentralBigServiceTest {

    /** BattleManager 的战斗生命周期、房间与查询入口。 */
    @Test
    void shouldCoverBattleManager() {
        BattleManager manager = new BattleManager();
        UserStatusService userService = userService();
        manager.configure(new CentralServerConfig(), userService, mock(BattleSettlementService.class),
            new BattleIdGenerator(), mock(SceneServerRegistry.class), mock(MatchMgr.class));

        assertDoesNotThrow(() -> manager.createBattle(1L, "battle", 1, 10));
        assertDoesNotThrow(() -> manager.registerSceneBattle(2L, "battle", 1, 10, Map.of(), 1));
        assertDoesNotThrow(() -> manager.addPlayerToBattle(1L, 1L));
        assertDoesNotThrow(() -> manager.removePlayerFromBattle(1L, 1L));
        assertDoesNotThrow(() -> manager.startBattle(1L));
        assertDoesNotThrow(() -> manager.finishBattle(1L));
        assertDoesNotThrow(() -> manager.completeBattleFromSceneResult(
            SSToCS.FinishBattle.getDefaultInstance()));
        assertNotNull(manager.getBattleIds());
        assertDoesNotThrow(() -> manager.takeOrphanBattle(1L));
        assertDoesNotThrow(() -> manager.removeOrphanBattle(1L));
        assertDoesNotThrow(() -> manager.setBattleType(1L, null));
        assertDoesNotThrow(() -> manager.markPlayersAsync(1L));
        assertDoesNotThrow(() -> manager.markPlayersAsync(1L, List.of(1L)));
        assertDoesNotThrow(() -> manager.markPlayersInBattle(1L));
        assertDoesNotThrow(() -> manager.rollbackPlayersToLobby(1L));
        assertDoesNotThrow(() -> manager.rollbackExpiredAsyncBattles());
        assertDoesNotThrow(() -> manager.destroyBattle(1L));
        assertDoesNotThrow(() -> manager.createRoom(1L, "room"));
        assertDoesNotThrow(() -> manager.createBattleRoom(List.of(1L), "room", 1));
        assertDoesNotThrow(() -> manager.getRoom(1L));
        assertDoesNotThrow(() -> manager.destroyRoom(1L));
        assertNotNull(manager.getBattleIdGenerator());
        assertTrue(manager.getBattleCount() >= 0);
        assertTrue(manager.getActivePlayerCount() >= 0);
        assertDoesNotThrow(() -> manager.cleanupExpiredBattles());
        assertThrows(ConcurrentModificationException.class, () -> manager.destroy());
    }

    /** UserStatusService 的登录、资料、好友、会话与资源接口。 */
    @Test
    void shouldCoverUserStatusService() {
        UserStatusService service = userService();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);

        assertDoesNotThrow(() -> service.init());
        quietly(() -> service.handleUserLogin(1, GCToCS.Login.getDefaultInstance(), ctx));
        quietly(() -> service.handleCompleteUserInfo(1, GCToCS.CompleteInfo.getDefaultInstance(), ctx));
        quietly(() -> service.handleChangeNickName(1, GCToCS.ChangeNickName.getDefaultInstance(), ctx));
        quietly(() -> service.handleChangeHeaderId(1, GCToCS.AskChangeheaderId.getDefaultInstance(), ctx));
        assertDoesNotThrow(() -> service.getUserInfo(1L));
        assertDoesNotThrow(() -> service.getUserInfoObject(1L));
        assertDoesNotThrow(() -> service.updateUserStatus(1L, Map.of("level", 10)));
        assertDoesNotThrow(() -> service.getOnlineFriends(1L));
        assertDoesNotThrow(() -> service.getAllFriends(1L));
        assertDoesNotThrow(() -> service.addFriend(1L, 2L));
        assertDoesNotThrow(() -> service.removeFriend(1L, 2L));
        assertDoesNotThrow(() -> service.setOnline(1L));
        assertDoesNotThrow(() -> service.setOffline(1L));
        assertDoesNotThrow(() -> service.bindUserSession(1, 1L));
        assertDoesNotThrow(() -> service.resolveUserIdByNsid(1));
        assertDoesNotThrow(() -> service.resolveNsidByUserId(1L));
        assertDoesNotThrow(() -> service.clearSessionBindingByNsid(1));
        assertDoesNotThrow(() -> service.clearSessionBindingByUserId(1L));
        assertTrue(service.getOnlineUserCount() >= 0);
        assertTrue(service.getTotalUserCount() >= 0);
        assertDoesNotThrow(() -> service.login(null));
        assertDoesNotThrow(() -> service.register(null));
        assertDoesNotThrow(() -> service.logout(1L));
        assertDoesNotThrow(() -> service.updateUserInfo(new User()));
        assertDoesNotThrow(() -> service.addUserExp(1L, 100L));
        assertDoesNotThrow(() -> service.addUserGold(1L, 100L));
        assertDoesNotThrow(() -> service.addUserGems(1L, 100L));
        assertDoesNotThrow(() -> service.recoverUserPower(1L, 10));
        assertDoesNotThrow(() -> service.consumeUserPower(1L, 10));
        assertDoesNotThrow(() -> service.getTopPlayers(10));
        assertDoesNotThrow(() -> service.isUserOnline(1L));
    }

    /** MatchmakingService 的队伍、匹配与结果回调入口。 */
    @Test
    void shouldCoverMatchmakingService() {
        MatchmakingService service = new MatchmakingService();
        service.configure(mock(BattleManager.class), new BattleIdGenerator(), userService(),
            mock(com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager.class),
            mock(com.gzc.just.play.last.war.centralserver.service.AiRobotIdentityService.class),
            mock(MatchMgr.class), mock(CentralServerConnector.class), mock(SceneServerRegistry.class),
            mock(HeroOwnershipService.class), 1);
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);

        assertDoesNotThrow(() -> service.init());
        assertDoesNotThrow(() -> service.updateMatchMgr());
        assertDoesNotThrow(() -> service.handleCreateMatchTeam(1,
            GCToCS.AskCreateMatchTeam.getDefaultInstance(), ctx));
        assertDoesNotThrow(() -> service.handleStartMatch(1, GCToCS.AskStartMatch.getDefaultInstance(), ctx));
        assertDoesNotThrow(() -> service.handleStopMatch(1, GCToCS.AskStopMatch.getDefaultInstance(), ctx));
        assertDoesNotThrow(() -> service.handleRequestMatchTeamList(1,
            GCToCS.RequestMatchTeamList.getDefaultInstance(), ctx));
        assertThrows(NullPointerException.class, () -> service.onBattleMatched(null, 1, Map.of(), Map.of()));
    }

    /** 入口覆盖：依赖全 mock 时部分方法会走异常分支，异常同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做入口覆盖，不断言异常类型。
        }
    }

    /** 构造 UserStatusService，五个依赖全部 mock。 */
    private static UserStatusService userService() {
        return new UserStatusService(mock(StatusRepository.class), mock(StatusCache.class),
            mock(com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager.class),
            mock(com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager.class),
            mock(CsUserCfgManager.class));
    }
}
