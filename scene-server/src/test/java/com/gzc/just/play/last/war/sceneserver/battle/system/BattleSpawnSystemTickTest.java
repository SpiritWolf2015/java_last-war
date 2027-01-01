package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchTestSupport;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("BattleSpawnSystem tick 编排拆分回归")
class BattleSpawnSystemTickTest {

    @Test
    @DisplayName("tick 应按通用野怪 Guide 祭坛顺序执行")
    void tickShouldRunSpawnStagesInOrder() {
        BattleSession session = BattleSessions.create(8801L, "spawn-tick-test");
        RecordingBattleSpawnSystem system = new RecordingBattleSpawnSystem(session, false);

        system.tick(1000L);

        assertEquals(List.of("wild", "guide", "altar"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离单阶段异常并继续后续阶段")
    void tickShouldIsolateStageFailureAndContinue() {
        BattleSession session = BattleSessions.create(8801L, "spawn-tick-test");
        RecordingBattleSpawnSystem system = new RecordingBattleSpawnSystem(session, true);

        assertDoesNotThrow(() -> system.tick(1000L));
        assertEquals(List.of("wild", "guide", "altar"), system.getCalls());
    }

    private static final class RecordingBattleSpawnSystem extends BattleSpawnSystem {
        private final List<String> calls = new ArrayList<>();

        private final boolean failGuideStage;

        private RecordingBattleSpawnSystem(BattleSession session, boolean failGuideStage) {
            super(session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
                                session.getPlayerRegistry(), session.getUnitRegistry(),
                    SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new AbsorbFpChangeService(new GameUnitWriteDao(
                            new SkillStateAccessImpl()),
                            QuerySupport.unitQuery(),
                        new GameUnitTableDao()), new CampRelationService(new ProcessGameObjectCampQueryDao()),
                    new NpcService(new BattlePojoQueryDao(),
                                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                                    BattleValueFactoryServices.DAO),
                            new GameObjectCampService(),
                        new NpcWriteDao(), BattleValueFactoryServices.DAO);
            this.failGuideStage = failGuideStage;
        }

        @Override
        public void processCommonWildMonsterBorn(long nowMillis) {
            calls.add("wild");
        }

        @Override
        public void processGuideBornSoldier(long nowMillis) {
            calls.add("guide");
            if (failGuideStage) {
                throw new IllegalStateException("guide stage failed");
            }
        }

        @Override
        public void processAltarBornSoldier(long nowMillis) {
            calls.add("altar");
        }

        private List<String> getCalls() {
            return calls;
        }
    }
}
