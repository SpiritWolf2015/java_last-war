package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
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
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;

@DisplayName("BattleSessionRuntimeFactory：创建与刷新 runtime")
class BattleSessionRuntimeFactoryTest {

    /** 模拟启动壳接线：构建根组件并把组件工厂与进程级单例集合交给战斗工厂。 */
    private static BattleSessionRuntimeFactory newFactory() {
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
        return factory;
    }

    @Test
    @DisplayName("createStartedRuntime 应创建并启动 battle session")
    void createStartedRuntimeShouldStartSession() {
        BattleSessionRuntimeFactory factory = newFactory();

        BattleRuntime runtime = factory.createStartedRuntime(
            9401L,
            SceneBattleType.MATCH, // 匹配战斗
            0,
            10,
            (battleId, msg, otherMsgId) -> {
            },
            (guid, otherMsgId, payload) -> true);

        BattleSession session = runtime.getBattleSession();
        try {
            assertNotNull(runtime.getBattleInfo());
            assertEquals(9401L, runtime.getBattleInfo().getBattleId());
            assertEquals(BattleState.SELECTING_HERO, BattleInfoServices.SERVICE.getStatus(runtime.getBattleInfo()));
            assertTrue(session.isRunning());
            assertNotNull(session.getProcessingThread());
        } finally {
            session.stop();
        }
    }

    @Test
    @DisplayName("FREE/ROOM/MATCH 应创建普通 runtime 且不启用 guide 规则")
    void normalBattleTypesShouldCreatePlainRuntimeWithoutGuideRule() {
        BattleSessionRuntimeFactory factory = newFactory();

        for (SceneBattleType type : new SceneBattleType[]{
            SceneBattleType.FREE,
            SceneBattleType.ROOM,
            SceneBattleType.MATCH,
            SceneBattleType.GUIDE2
        }) {
            BattleRuntime runtime = factory.createStartedRuntime(
                9500L + type.getCode(),
                type,
                0,
                10,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true);
            BattleSession session = runtime.getBattleSession();
            try {
                assertFalse(session.getCapabilityBundle().supportsGuideBattleSpecialization(),
                    type + " 不应启用 guide runtime");
                assertNull(runtime.getHurtRuleService().getGuideBattleEventRuleIfPresent(),
                    type + " 不应隐式创建 guide rule");
                assertEquals(type, runtime.getBattleInfo().getBattleType());
                assertEquals(BattleState.SELECTING_HERO, session.getBattleState());
            } finally {
                session.stop();
            }
        }
    }

    @Test
    @DisplayName("GUIDE1 应创建 GuideBattleSession 并启用 guide rule")
    void guide1ShouldCreateGuideRuntime() {
        BattleSessionRuntimeFactory factory = newFactory();

        BattleRuntime runtime = factory.createStartedRuntime(
            9511L,
            SceneBattleType.GUIDE1,
            0,
            10,
            (battleId, msg, otherMsgId) -> {
            },
            (guid, otherMsgId, payload) -> true);

        BattleSession session = runtime.getBattleSession();
        try {
            assertInstanceOf(GuideBattleSession.class, session);
            assertTrue(session.getCapabilityBundle().supportsGuideBattleSpecialization());
            assertNotNull(runtime.getHurtRuleService().getGuideBattleEventRuleIfPresent());
            assertEquals(SceneBattleType.GUIDE1, runtime.getBattleInfo().getBattleType());
            assertEquals(BattleState.SELECTING_HERO, session.getBattleState());
        } finally {
            session.stop();
        }
    }
}
