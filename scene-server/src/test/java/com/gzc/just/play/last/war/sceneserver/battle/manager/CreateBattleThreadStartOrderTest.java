package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateGlobalActorCommandSink;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;

/**
 * Requirement：建战装配期 SHALL NOT 依赖尚未启动的 owner 线程。
 *
 * <p>对应 spec create-battle-thread-start-order：S1「装配期加人后启动」由
 * {@code scenarioS1_pendingSessionAcceptsPlayerThenStarts} 覆盖，S2「建战入口成功路径」由
 * {@code scenarioS2_createBattleRequestSucceeds} 覆盖。
 * 用真实 EnhancedBattleSessionManager 与真实 BattleSessionRuntimeFactory 复现生产时序，
 * SHALL NOT 用 mock manager 绕过装配期 getProcessingThread() 为 null 这一关键状态。
 */
@DisplayName("建战装配期 owner 线程启动顺序门禁")
class CreateBattleThreadStartOrderTest {

    /** 模拟启动壳接线：构建根组件并把组件工厂与进程级单例集合交给战斗工厂。 */
    private static EnhancedBattleSessionManager newManager() {
        ProcessSingletonSeed seed = new ProcessSingletonSeed(mock(NavMapManager.class),
            new GuideHurtBuildConfigManager(), new MapObjConfigManager(), new AltarBornNpcConfigManager(),
            new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(), new RobotAiConfigManager(),
            new PassiveSkillConfigManager(new ProcessPassiveEffectConfigQueryDao(),
                new PassiveSkillTriggerTypeService(), PassiveConfigServices.EFFECT, PassiveConfigServices.SKILL,
                    BattleValueFactoryServices.DAO, new PassiveSkillConfigStoreImpl()),
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                new UnitConfigManager(),
            mock(EnhancedBattleSessionManager.class), mock(BattleFinishProtectConfig.class),
            new MapBaseConfigManager(), mock(BattleService.class), mock(BattleEntryAppService.class),
            mock(GateServerManager.class), new SceneFunctionSwitchManager());
        BattleComponent.Factory componentFactory = DaggerBattleRootComponent.builder()
            .singletonSeed(seed)
            .build()
            .battleComponentFactory();
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(new SceneProcessConfig(),
            BattleInfoServices.SERVICE);
        factory.initialize(componentFactory, seed);
        EnhancedBattleSessionManager manager =
            new EnhancedBattleSessionManager(new BattleSessionRegistry(),
                factory, new UserNetRegistry(),
                mock(GateServerManager.class), new ProcessBattleUserInfoQueryDao(), new ProcessBattleInfoQueryDao(),
                new UserNetInfoService(), BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE);
        manager.setGlobalActor(new ImmediateGlobalActorCommandSink());
        return manager;
    }

    /** 构造一个带真人玩家信息的 CreateBattle 请求。 */
    private static CSToSS.CreateBattle createBattleRequest(long battleId) {
        CSToSS.CreateBattle.CreateBattleUserInfo user = CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
            .setGuid(2L)
            .setNickName("tester")
            .setSeat(1)
            .setUsernetinfo(CSToSS.SUserNetInfo.newBuilder()
                .setN32GSID(1)
                .setN32GCNSID(1016)
                .build())
            .build();
        return CSToSS.CreateBattle.newBuilder()
            .setBattleid(battleId)
            .setMapid(1001)
            .addUserinfo(user)
            .build();
    }

    /** S1 装配期加人后启动：pending session 的 getProcessingThread() 为 null 时加人 SHALL 不抛异常。 */
    @Test
    @DisplayName("S1 装配期加人后启动：owner 线程未启动时加人不依赖线程名")
    void scenarioS1_pendingSessionAcceptsPlayerThenStarts() {
        EnhancedBattleSessionManager manager = newManager();
        BattleInfo battle = manager.createBattleWithId(9701L, SceneBattleType.MATCH, 1001, 10);
        BattleSession session = manager.getBattleSession(9701L);
        try {
            assertNotNull(battle, "建战应返回战斗信息");
            assertNull(session.getProcessingThread(), "pending-start 阶段 owner 线程 SHALL 尚未启动");

            BattleUserInfo userInfo = new BattleUserInfo();
            userInfo.setUserId(2L);
            userInfo.setNickname("tester");
            assertTrue(manager.addPlayerToBattle(9701L, userInfo), "装配期加人 SHALL 成功");
            assertEquals(1, BattleInfoServices.SERVICE.getPlayerCount(battle), "玩家数应已写入");

            manager.startBattle(9701L);
            assertNotNull(session.getProcessingThread(), "startBattle 后 owner 线程 SHALL 已启动");
            assertTrue(session.isRunning(), "startBattle 后会话 SHALL 处于 running");
        } finally {
            session.stop();
        }
    }

    /** S2 建战入口成功路径：handleCreateBattle SHALL 返回 true 且战斗进入 running。 */
    @Test
    @DisplayName("S2 建战入口成功路径：不回 CreateBattleResponse success=false")
    void scenarioS2_createBattleRequestSucceeds() {
        EnhancedBattleSessionManager manager = newManager();
        BattleMessageService service = new BattleMessageService(manager, mock(GateServerManager.class),
            new BattlePhaseDurationConfig(2, 3, 4), mock(ServerConnectionManager.class),
            new ProcessBattleUserInfoQueryDao(), new ProcessBattleInfoQueryDao(), new BattleTypeService(),
                BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE, BattleValueFactoryServices.DAO);

        assertTrue(service.handleCreateBattle(null, null, 0, createBattleRequest(9702L).toByteArray()),
            "建战 SHALL 走 CreateBattleResponse 成功路径");

        BattleSession session = manager.getBattleSession(9702L);
        try {
            assertNotNull(session, "建战 SHALL 登记战斗会话");
            assertTrue(session.isRunning(), "建战完成后 owner 线程 SHALL 已启动");
            assertNotNull(session.getProcessingThread(), "建战完成后线程 SHALL 非 null");
            assertEquals(1, BattleInfoServices.SERVICE.getPlayerCount(manager.getBattleInfo(9702L)),
                "真人玩家 SHALL 已装配进战斗");
        } finally {
            session.stop();
        }
    }
}
