package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@DisplayName("BattleSessionRuntimeFactory：创建与刷新 runtime")
class BattleSessionRuntimeFactoryTest {

    @Test
    @DisplayName("createStartedRuntime 应创建并启动 battle session")
    void createStartedRuntimeShouldStartSession() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager, new GuideHurtBuildConfigManager(),
                new MapObjConfigManager(), new AltarBornNpcConfigManager(),
                new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
                new RobotAiConfigManager(), new PassiveSkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());

        BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
                9401L,
                BattleInfo.BattleType.MATCH, // 匹配战斗
                0,
                10,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true
        );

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
    @DisplayName("refreshExistingRuntime 应刷新 battle 元信息")
    void refreshExistingRuntimeShouldRefreshBattleInfo() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager, new GuideHurtBuildConfigManager(),
                new MapObjConfigManager(), new AltarBornNpcConfigManager(),
                new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
                new RobotAiConfigManager(), new PassiveSkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());

        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9402L);
        BattleSession session = new BattleSession(9402L, "runtime-refresh");

        factory.refreshExistingRuntime(
                battleInfo,
                session,
                BattleInfo.BattleType.FREE, // 自由战斗（原 PVE）
                0,
                6,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true
        );

        assertEquals(BattleInfo.BattleType.FREE, battleInfo.getBattleType());
        assertEquals(6, battleInfo.getMaxPlayers());
        assertEquals(Integer.valueOf(0), battleInfo.getMapId());
        assertEquals(Integer.valueOf(0), session.getMapId());
    }

    @Test
    @DisplayName("FREE/ROOM/MATCH 应创建普通 runtime 且不启用 guide 规则")
    void normalBattleTypesShouldCreatePlainRuntimeWithoutGuideRule() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager, new GuideHurtBuildConfigManager(),
                new MapObjConfigManager(), new AltarBornNpcConfigManager(),
                new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
                new RobotAiConfigManager(), new PassiveSkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());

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
                    (guid, otherMsgId, payload) -> true
            );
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
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager, new GuideHurtBuildConfigManager(),
                new MapObjConfigManager(), new AltarBornNpcConfigManager(),
                new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
                new RobotAiConfigManager(), new PassiveSkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());

        BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
                9511L,
                BattleInfo.BattleType.GUIDE1,
                0,
                10,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true
        );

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

    @Test
    @DisplayName("runtime specialization 不匹配时应要求重建")
    void shouldRequireReplacementWhenSpecializationMismatches() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager, new GuideHurtBuildConfigManager(),
                new MapObjConfigManager(), new AltarBornNpcConfigManager(),
                new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
                new RobotAiConfigManager(), new PassiveSkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(),
                new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());
        BattleSession normal = new BattleSession(9521L, "normal");
        GuideBattleSession guide = new GuideBattleSession(9522L, "guide");

        assertTrue(factory.requiresRuntimeReplacement(normal, BattleInfo.BattleType.GUIDE1));
        assertTrue(factory.requiresRuntimeReplacement(guide, BattleInfo.BattleType.MATCH));
        assertFalse(factory.requiresRuntimeReplacement(normal, BattleInfo.BattleType.MATCH));
        assertFalse(factory.requiresRuntimeReplacement(guide, BattleInfo.BattleType.GUIDE1));
    }
}

