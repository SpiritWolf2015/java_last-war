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

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

@DisplayName("BattleSessionRuntimeFactory：创建与刷新 runtime")
class BattleSessionRuntimeFactoryTest {

    /** 模拟 Spring 装配期的 setter 注入：战斗对象图会 eager 创建 22 个 handler，需要这些进程级 bean。 */
    private static BattleSessionRuntimeFactory newFactory() {
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(
            mock(NavMapManager.class), new GuideHurtBuildConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(),
            new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
            new RobotAiConfigManager(), new PassiveSkillConfigManager(),
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
            new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());
        factory.setEnhancedBattleSessionManager(mock(EnhancedBattleSessionManager.class));
        factory.setBattleService(mock(BattleService.class));
        factory.setBattleGoodsService(mock(BattleGoodsService.class));
        factory.setBattleRecoveryAppService(mock(BattleRecoveryAppService.class));
        factory.setBattleSpecialActionAppService(mock(BattleSpecialActionAppService.class));
        factory.setBattleCombatAppService(mock(BattleCombatAppService.class));
        factory.setBattleEntryAppService(mock(BattleEntryAppService.class));
        factory.setBattlePhaseAppService(mock(BattlePhaseAppService.class));
        factory.setGateServerManager(mock(GateServerManager.class));
        return factory;
    }

    @Test
    @DisplayName("createStartedRuntime 应创建并启动 battle session")
    void createStartedRuntimeShouldStartSession() {
        BattleSessionRuntimeFactory factory = newFactory();

        BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
            9401L,
            BattleInfo.BattleType.MATCH, // 匹配战斗
            0,
            10,
            null,
            (battleId, msg, otherMsgId) -> {
            },
            (guid, otherMsgId, payload) -> true);

        BattleSession session = runtime.getBattleSession();
        try {
            assertNotNull(runtime.getBattleInfo());
            assertEquals(9401L, runtime.getBattleInfo().getBattleId());
            assertEquals(BattleState.SELECTING_HERO, runtime.getBattleInfo().getStatus());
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

        for (BattleInfo.BattleType type : new BattleInfo.BattleType[]{
            BattleInfo.BattleType.FREE,
            BattleInfo.BattleType.ROOM,
            BattleInfo.BattleType.MATCH,
            BattleInfo.BattleType.GUIDE2
        }) {
            BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
                9500L + type.getCode(),
                type,
                0,
                10,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true);
            BattleSession session = runtime.getBattleSession();
            try {
                assertFalse(session.supportsGuideBattleSpecialization(), type + " 不应启用 guide runtime");
                assertNull(session.getGuideBattleEventRuleIfPresent(), type + " 不应隐式创建 guide rule");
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

        BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
            9511L,
            BattleInfo.BattleType.GUIDE1,
            0,
            10,
            null,
            (battleId, msg, otherMsgId) -> {
            },
            (guid, otherMsgId, payload) -> true);

        BattleSession session = runtime.getBattleSession();
        try {
            assertInstanceOf(GuideBattleSession.class, session);
            assertTrue(session.supportsGuideBattleSpecialization());
            assertNotNull(session.getGuideBattleEventRuleIfPresent());
            assertEquals(BattleInfo.BattleType.GUIDE1, runtime.getBattleInfo().getBattleType());
            assertEquals(BattleState.SELECTING_HERO, session.getBattleState());
        } finally {
            session.stop();
        }
    }
}
