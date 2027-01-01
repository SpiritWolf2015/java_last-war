package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchTestSupport;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * SSFuncSwitch 三路门控与首兵总闸的验收测试。
 *
 * <p>对齐 C++ {@code SSBattle.cpp:585-600} 三路独立 if 与 {@code :548-562} 的
 * {@code m_bIsCanRushNpc} 总闸；用 RecordingSpawnSystem 记录 tick 实际分发的 stage，
 * 避免依赖真实出兵配置与 NPC 结果。
 */
@DisplayName("SSFuncSwitch 三路门控与首兵总闸")
class SceneFunctionSwitchGateTest {

    private static final int MAP_ID = 1001;

    @Test
    @DisplayName("默认全关：六字段清零，三路与 log/gm 均关闭")
    void defaultSwitchesAreAllOff() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        assertFalse(manager.isMonsterEnabled(), "monster switch SHALL default off");
        assertFalse(manager.isAltarEnabled(), "altar switch SHALL default off");
        assertFalse(manager.isSolderEnabled(), "solder switch SHALL default off");
        assertFalse(manager.isLogEnabled(), "log switch SHALL default off");
        assertFalse(manager.isGmEnabled(), "gm switch SHALL default off");
        assertEquals(0, manager.getLogRefreshTime(), "refreshTime SHALL default zero");
    }

    @Test
    @DisplayName("六字段全 1：逐字段 >0 转 bool，三路与 log/gm 均打开")
    void allOneMessageEnablesAllRoutes() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        manager.update(switchMsg(1, 1, 1, 1, 1, 120000));
        assertTrue(manager.isMonsterEnabled());
        assertTrue(manager.isAltarEnabled());
        assertTrue(manager.isSolderEnabled());
        assertTrue(manager.isLogEnabled());
        assertTrue(manager.isGmEnabled());
        assertEquals(120000, manager.getLogRefreshTime());
    }

    @Test
    @DisplayName("单独关一路不影响其它：monster=0 时仅野怪路关闭")
    void disablingOneRouteDoesNotAffectOthers() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        manager.update(switchMsg(1, 1, 1, 0, 1, 120000));
        assertFalse(manager.isMonsterEnabled());
        assertTrue(manager.isAltarEnabled());
        assertTrue(manager.isSolderEnabled());
    }

    @Test
    @DisplayName("null 消息不改写当前状态")
    void nullMessageKeepsCurrentState() {
        SceneFunctionSwitchManager manager = SceneFunctionSwitchTestSupport.allEnabled();
        manager.update(null);
        assertTrue(manager.isSolderEnabled());
        assertTrue(manager.isMonsterEnabled());
    }

    @Test
    @DisplayName("默认全关时 tick 只跑无条件 GUIDE_BORN")
    void tickWithAllOffRunsOnlyGuideBorn() {
        RecordingSpawnSystem system = new RecordingSpawnSystem(newSession(9301L),
            new SceneFunctionSwitchManager());
        system.tick(1000L);
        assertEquals(List.of("guide"), system.getCalls());
    }

    @Test
    @DisplayName("全开时 tick 按 WILD/GUIDE/ALTAR/SOLDER 顺序执行四路")
    void tickWithAllOnRunsAllFourStages() {
        RecordingSpawnSystem system = new RecordingSpawnSystem(newSession(9302L),
            SceneFunctionSwitchTestSupport.allEnabled());
        system.tick(1000L);
        assertEquals(List.of("wild", "guide", "altar", "solder"), system.getCalls());
    }

    @Test
    @DisplayName("单独关一路不影响其它 stage：monster=0 时少跑 WILD_BORN")
    void tickWithOneRouteOffStillRunsOthers() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        manager.update(switchMsg(1, 1, 1, 0, 1, 120000));
        RecordingSpawnSystem system = new RecordingSpawnSystem(newSession(9303L), manager);
        system.tick(1000L);
        assertEquals(List.of("guide", "altar", "solder"), system.getCalls());
    }

    @Test
    @DisplayName("未到首兵解锁时刻四路都不执行；到点后按开关执行")
    void tickBeforeUnlockIsFullyGated() {
        RecordingSpawnSystem system = new RecordingSpawnSystem(newSession(9304L),
            SceneFunctionSwitchTestSupport.allEnabled());
        system.initSolderBorn(MAP_ID);
        long unlockAt = system.getSolderNextBornCdMillis();
        system.tick(unlockAt - 1);
        assertTrue(system.getCalls().isEmpty(), "before unlock SHALL NOT run any spawn stage");
        system.tick(unlockAt);
        assertEquals(List.of("wild", "guide", "altar", "solder"), system.getCalls());
    }

    private static BattleSession newSession(long battleId) {
        BattleComponent component =
            BattleSessions.createComponent(battleId, "func-switch-gate-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setMapBaseConfig(new MapBaseConfigManager());
        component.configLookupImpl().setAltarBornNpcConfig(new AltarBornNpcConfigManager());
        return session;
    }

    private static CSToSS.SSGameFuncSwitch switchMsg(int log, int gm, int solder,
        int monster, int altar, int refreshTime) {
        return CSToSS.SSGameFuncSwitch.newBuilder()
            .setLogWitch(log)
            .setGmWitch(gm)
            .setSolderwitch(solder)
            .setMonsterwitch(monster)
            .setAltarsolderwitch(altar)
            .setLogrefshtime(refreshTime)
            .build();
    }

    /** 记录 tick 实际分发的 stage；四个 processXxx 由 TickAction 经虚方法分派调用。 */
    private static final class RecordingSpawnSystem extends BattleSpawnSystem {

        private final List<String> calls = new ArrayList<>();

        private RecordingSpawnSystem(BattleSession session, SceneFunctionSwitchManager manager) {
            super(session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
                                session.getPlayerRegistry(), session.getUnitRegistry(), manager,
                    QuerySupport.unitQuery(), HeroServices.SERVICE,
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                                        new AbsorbFpChangeService(new GameUnitWriteDao(
                                            new SkillStateAccessImpl()),
                        QuerySupport.unitQuery(), new GameUnitTableDao()),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                    new GameObjectCampService(), new NpcWriteDao(), BattleValueFactoryServices.DAO);
        }

        @Override
        public void processCommonWildMonsterBorn(long nowMillis) {
            calls.add("wild");
        }

        @Override
        public void processGuideBornSoldier(long nowMillis) {
            calls.add("guide");
        }

        @Override
        public void processAltarBornSoldier(long nowMillis) {
            calls.add("altar");
        }

        @Override
        public void processSolderBorn(long nowMillis) {
            calls.add("solder");
        }

        private List<String> getCalls() {
            return calls;
        }
    }
}
