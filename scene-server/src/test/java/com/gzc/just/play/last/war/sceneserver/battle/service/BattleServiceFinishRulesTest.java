package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * 战斗结束规则在 BattleService 侧的行为：C++ 只有推基地 / 全员离线 / GM 三类结束条件，
 * 既没有全灭即结束，也没有任何固定时长超时。
 */
@ExtendWith(MockitoExtension.class)
class BattleServiceFinishRulesTest {

    private static final long BATTLE_ID = 7777L;

    private BattleService svc;

    private EnhancedBattleSessionManager mgr;

    private BattleSession session;

    private BattleMapNpcManager mapNpcManager;

    @BeforeEach
    void setUp() throws Exception {
        svc = new BattleService();
        mgr = mock(EnhancedBattleSessionManager.class);
        session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        // 心跳只投递 command、阶段推进由 owner 线程执行；单测里让 command 同步执行以模拟 owner 线程
        lenient().doAnswer(inv -> {
            BattleCommand cmd = inv.getArgument(0);
            try {
                cmd.execute(session);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        }).when(session).offerCommand(any(), any(BattleCommand.class));
        mapNpcManager = mock(BattleMapNpcManager.class);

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
        setField(svc, "serverConnectionManager", mock(ServerConnectionManager.class));
        BattleFinishRulesService finishRules =
                        new BattleFinishRulesService(new MapBaseConfigManager(),
                new BattleFinishProtectConfig(), BattleUserInfoServices.SERVICE,
                    new NpcService(new BattlePojoQueryDao(),
                    new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new ProcessGameObjectCampQueryDao());
        lenient().when(session.getFinishRules()).thenReturn(finishRules);
    }

    @Test
    @DisplayName("打满 30 秒（或任意时长）且无人推基地、无人离线：不应自动结束")
    void inProgressLongEnough_shouldNotAutoFinish() {
        BattleInfo battle = battleInProgress(60_000L, false);

        svc.advanceBattlePhase(battle, System.currentTimeMillis(), null);

        assertSame(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(battle));
        verify(mgr, never()).endBattle(BATTLE_ID);
    }

    @Test
    @DisplayName("一方全灭：不应结束战斗（C++ 无此规则）")
    void oneTeamEliminated_shouldNotFinish() {
        BattleInfo battle = battleInProgress(5_000L, false);
        for (BattleUserInfo u : battle.getPlayerInfos().values()) {
            u.setCurrentHealth(0);
            u.setAlive(false);
        }

        svc.advanceBattlePhase(battle, System.currentTimeMillis(), null);

        assertSame(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(battle));
        verify(mgr, never()).endBattle(BATTLE_ID);
    }

    @Test
    @DisplayName("bootstrap：应按 MapObjCfg 创建静态建筑（对齐 C++ LoadMapConfigNpc）")
    void bootstrap_shouldCreateStaticBuildings() throws Exception {
        BattleInfo battle = battleInProgress(1_000L, false);
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());

        java.lang.reflect.Method bootstrap = BattleService.class.getDeclaredMethod(
            "bootstrapBattleWorldIfNeeded", BattleInfo.class, String.class,
            BattlePhaseContextAccess.class);
        bootstrap.setAccessible(true);
        bootstrap.invoke(svc, battle, "unitTest", context);

        verify(context).loadMapConfigNpc();
    }

    @Test
    @DisplayName("BattleService 不应再残留 30 秒超时常量与全灭判定")
    void legacyFinishRules_shouldBeRemoved() {
        assertThrows(NoSuchFieldException.class,
            () -> BattleService.class.getDeclaredField("IN_PROGRESS_AUTO_FINISH_MS"));
        assertThrows(NoSuchMethodException.class,
            () -> BattleService.class.getDeclaredMethod("determineWinnerTeamIfAny", BattleInfo.class));
    }

    @Test
    @DisplayName("结束时 BattleFinish.bulidguid 应为败方基地的 objIdx（不是 battleId）")
    void finishBattle_shouldBroadcastLoserBaseObjIdx() {
        BattleInfo battle = battleInProgress(5_000L, false);
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());
        when(mgr.getBattleInfo(BATTLE_ID)).thenReturn(battle);
        when(context.resolveLoserBaseObjGuid(2)).thenReturn(6L);

        svc.finishBattleById(BATTLE_ID, 2, "baseDestroyed:camp=2", context);

        ArgumentCaptor<com.google.protobuf.Message> captor =
            ArgumentCaptor.forClass(com.google.protobuf.Message.class);
        verify(context).sendMsgToOB(captor.capture(), anyInt());
        Object captured = captor.getValue();
        assertTrue(captured instanceof GSToGC.BattleFinish, "captured=" + captured);
        GSToGC.BattleFinish finish = (GSToGC.BattleFinish) captured;
        assertEquals(6L, finish.getBulidguid());
        assertEquals(2, battle.getWinnerTeamId());
        verify(mgr).endBattle(BATTLE_ID);
    }

    private static BattleInfo battleInProgress(long elapsedMillis, boolean offline) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(BATTLE_ID);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.IN_PROGRESS);
        battle.setStartTime(System.currentTimeMillis() - elapsedMillis);
        for (int i = 0; i < 2; i++) {
            BattleUserInfo user = new BattleUserInfo();
            user.setUserId(2001L + i);
            user.setTeamId(i + 1);
            BattleUserInfoServices.SERVICE.setIsObserver(user, false);
            user.setOffline(offline);
            user.setCurrentHealth(100);
            user.setAlive(true);
            battle.getPlayerInfos().put(user.getUserId(), user);
        }
        return battle;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
