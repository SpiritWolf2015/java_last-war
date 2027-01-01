package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleSeedDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * 战斗心跳阶段推进系统：验证 owner 线程 100ms 节拍下的选人 / 选符文 / 加载超时推进与阶段推进入口委托。
 *
 * <p>IN_PROGRESS 阶段的全员离线终态判定同样由 {@code BattleService.advanceBattlePhase} 这一入口驱动
 * （{@code handleInProgressPhase}），因此委托链用例覆盖终态回调的入口。
 */
@DisplayName("BattleHeartbeatTickSystem：owner 线程心跳阶段推进")
class BattleHeartbeatTickSystemTest {

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    private static BattleInfo battleWithOnePlayer(BattleState state, long battleId) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        BattleInfoServices.SERVICE.setStatus(battle, state);
        battle.setStartTime(System.currentTimeMillis() - 1_000L);
        BattleUserInfo user = new BattleUserInfo();
        user.setUserId(battleId * 10);
        user.setBattleId(battleId);
        BattleUserInfoServices.SERVICE.setIsObserver(user, false);
        battle.getPlayerInfos().put(user.getUserId(), user);
        return battle;
    }

    private static BattleHeartbeatTickSystem tickSystemFor(BattleService svc, BattleInfo battle,
        BattlePhaseContextAccess context) {
        BattleSeed seed = new BattleSeed(battle.getBattleId(), "Battle-Test", 0L,
            SceneBattleType.MATCH, null, null, null, battle, 0L, null, null);
        return new BattleHeartbeatTickSystem(svc, new BattleSeedDao(seed), context);
    }

    private static BattleService battleService(EnhancedBattleSessionManager mgr) {
        BattleService svc = new BattleService();
        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());
        setField(svc, "gateServerManager", mock(GateServerManager.class));
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig(2, 3, 4));
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        return svc;
    }

    @Test
    @DisplayName("选人阶段超时 SHALL 推进到 SELECTING_RUNE")
    void selectHeroTimeoutShouldAdvanceToSelectingRune() {
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        BattleInfo battle = battleWithOnePlayer(BattleState.SELECTING_HERO, 8101L);
        long now = System.currentTimeMillis();
        battle.setSelectHeroDeadline(now - 1L);

        tickSystemFor(battleService(mgr), battle, mock(BattlePhaseContextAccess.class)).tick(now);

        assertEquals(BattleState.SELECTING_RUNE, BattleInfoServices.SERVICE.getStatus(battle));
    }

    @Test
    @DisplayName("选符文阶段超时 SHALL 推进到 LOADING")
    void selectRuneTimeoutShouldAdvanceToLoading() {
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        BattleInfo battle = battleWithOnePlayer(BattleState.SELECTING_RUNE, 8102L);
        long now = System.currentTimeMillis();
        battle.setSelectRuneDeadline(now - 1L);

        tickSystemFor(battleService(mgr), battle, mock(BattlePhaseContextAccess.class)).tick(now);

        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(battle));
    }

    @Test
    @DisplayName("加载阶段超时 SHALL 推进到 IN_PROGRESS")
    void loadingTimeoutShouldAdvanceToInProgress() {
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        BattleInfo battle = battleWithOnePlayer(BattleState.LOADING, 8103L);
        long now = System.currentTimeMillis();
        BattleInfoServices.SERVICE.setLoadingDeadline(battle, now - 1L);

        tickSystemFor(battleService(mgr), battle, mock(BattlePhaseContextAccess.class)).tick(now);

        assertEquals(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(battle));
    }

    @Test
    @DisplayName("tick SHALL 把本场 battleInfo 与 now 委托给阶段推进（含 IN_PROGRESS 终态判定入口）")
    void tickShouldDelegateToOwnerThreadPhaseAdvance() {
        BattleService svc = mock(BattleService.class);
        BattleInfo battle = battleWithOnePlayer(BattleState.IN_PROGRESS, 8104L);
        long now = 9_000L;
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());

        tickSystemFor(svc, battle, context).tick(now);

        verify(svc).advanceBattlePhase(battle, now, context);
    }
}
