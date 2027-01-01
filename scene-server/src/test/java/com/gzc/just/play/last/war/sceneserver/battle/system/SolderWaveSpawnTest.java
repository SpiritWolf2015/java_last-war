package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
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
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchTestSupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("兵线小兵出兵（对齐 C++ OnBornNPCFunc / SSSolderSev）")
class SolderWaveSpawnTest {

    private static final int MAP_ID = 1001;

    private static BattleSession newSession(long battleId) {
        BattleComponent component =
            BattleSessions.createComponent(battleId, "solder-wave-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setMapBaseConfig(new MapBaseConfigManager());
        component.configLookupImpl().setAltarBornNpcConfig(new AltarBornNpcConfigManager());
        return session;
    }

    /** 统计当前战场上某兵种的小兵数量。 */
    private static int countByNpcType(BattleSession session, int npcTypeId) {
        int count = 0;
        for (GameUnit unit : session.getCapabilityBundle().getAllUnits()) {
            if (unit instanceof NPC npc && npc.getNpcTypeId() == npcTypeId) {
                count++;
            }
        }
        return count;
    }

    private static List<NPC> solderNpcs(BattleSession session) {
        List<NPC> list = new ArrayList<>();
        for (GameUnit unit : session.getCapabilityBundle().getAllUnits()) {
            if (unit instanceof NPC npc && npc.getNpcName() != null && npc.getNpcName().startsWith("solder-born-")) {
                list.add(npc);
            }
        }
        return list;
    }

    @Test
    @DisplayName("首兵延迟前不出兵，到点后四条兵线各出一只并按 BatmanID[0] 取兵种")
    void firstWaveShouldSpawnAfterBatmanDelay() {
        BattleSession session = newSession(9101L);
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);

        assertEquals(0L, system.getSolderNextBornCdMillis(), "未 init 前 CD 为 0，恒不出兵");
        system.processSolderBorn(System.currentTimeMillis() + 60_000);
        assertTrue(solderNpcs(session).isEmpty(), "未 init 前不应出兵");

        long before = System.currentTimeMillis();
        system.initSolderBorn(MAP_ID);
        long cd = system.getSolderNextBornCdMillis();
        assertTrue(cd - before >= 15000L && cd - before <= 17000L,
            "首兵延迟应为 BatmanDelay=15000ms，实际 " + (cd - before));

        system.processSolderBorn(cd - 1);
        assertTrue(solderNpcs(session).isEmpty(), "未到首兵延迟不应出兵");

        system.processSolderBorn(cd);
        List<NPC> born = solderNpcs(session);
        assertEquals(4, born.size(), "四条兵线各出一只");
        // WayID 1 与 3 的 BatmanID 都是 20010，WayID 2 与 4 都是 20012
        assertEquals(2, countByNpcType(session, 20010), "WayID 1/3 首只取 BatmanID[0]=20010");
        assertEquals(2, countByNpcType(session, 20012), "WayID 2/4 首只取 BatmanID[0]=20012");

        // 阵营取该兵线的 Camp
        Map<Integer, Integer> campByType = new HashMap<>();
        for (NPC npc : born) {
            campByType.put(npc.getNpcTypeId(), npc.getCamp().getCode());
        }
        assertEquals(GameObjectCamp.CAMP_2.getCode(), campByType.get(20010), "WayID 1/3 的 Camp=2");
        assertEquals(GameObjectCamp.CAMP_1.getCode(), campByType.get(20012), "WayID 2/4 的 Camp=1");

        // 出兵后应挂上兵线路径并沿路巡线
        for (NPC npc : born) {
            assertFalse(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                    BattleValueFactoryServices.DAO).getOccupyPath(npc).isEmpty(), "小兵出生后应挂上兵线路径");
        }

        assertEquals(cd + 1000L, system.getSolderNextBornCdMillis(), "未出满一轮时 CD 走 SingleBatmanInterval");
        assertEquals(1, system.getSolderBornPos(1));
        assertEquals(0, system.getSolderBornTimes(1));
    }

    @Test
    @DisplayName("出满 BatmanTotal 后 pos 归零、times 递增、CD 切 BatchBatmanInterval")
    void posShouldResetAfterFullBatchAndCdSwitchToBatchInterval() {
        BattleSession session = newSession(9102L);
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);
        system.initSolderBorn(MAP_ID);

        // 进入 Playing 的首次 tick（早于首兵 CD，首兵延迟仍以建战时刻起算）
        system.processSolderBorn(system.getSolderNextBornCdMillis() - 1);
        assertTrue(solderNpcs(session).isEmpty());

        long now = system.getSolderNextBornCdMillis();
        long lastNow = now;
        // 第 1 轮：4 次 tick，每次四条兵线各出 1 只（每只间隔 1000ms）
        for (int i = 0; i < 4; i++) {
            lastNow = now;
            system.processSolderBorn(now);
            now = system.getSolderNextBornCdMillis();
        }
        assertEquals(16, solderNpcs(session).size(), "第一轮 4 条兵线 × 4 只");
        assertEquals(0, system.getSolderBornPos(1), "出满后 pos 归零");
        assertEquals(1, system.getSolderBornTimes(1), "出满后 times 递增");
        assertEquals(lastNow + 30000L, system.getSolderNextBornCdMillis(),
            "出满一轮后 CD 应切 BatchBatmanInterval=30000");

        long nextCd = system.getSolderNextBornCdMillis();
        // 轮间隔未到不出兵
        system.processSolderBorn(nextCd - 1);
        assertEquals(16, solderNpcs(session).size(), "轮间隔内不应出兵");

        system.processSolderBorn(nextCd);
        assertEquals(20, solderNpcs(session).size(), "轮间隔到点后进入第 2 轮");
        assertEquals(1, system.getSolderBornPos(1));
        assertEquals(1, system.getSolderBornTimes(1));
    }

    @Test
    @DisplayName("轮次满足 SiegeVehicles 倍数时出工程车，并把轮次归零")
    void chariotShouldSpawnWhenTimesHitsSiegeVehiclesMultiple() {
        BattleSession session = newSession(9103L);
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);
        system.initSolderBorn(MAP_ID);

        // 进入 Playing 的首次 tick
        system.processSolderBorn(system.getSolderNextBornCdMillis() - 1);

        long now = system.getSolderNextBornCdMillis();
        // times 0..3 共 4 轮 × 每轮 4 只 = 16 只，之后 times=4 命中 SiegeVehicles=4
        for (int i = 0; i < 16; i++) {
            system.processSolderBorn(now);
            now = system.getSolderNextBornCdMillis();
        }
        assertEquals(64, solderNpcs(session).size(), "4 轮 × 4 条兵线 × 4 只");
        assertEquals(4, system.getSolderBornTimes(1), "第 4 轮结束后 times 应为 4");
        assertEquals(0, system.getSolderBornPos(1));
        assertEquals(0, countByNpcType(session, 20020), "未命中前不应出工程车");
        assertEquals(0, countByNpcType(session, 20021), "未命中前不应出工程车");

        system.processSolderBorn(now);
        assertEquals(68, solderNpcs(session).size(), "命中轮次时四条兵线各出一只工程车");
        assertEquals(2, countByNpcType(session, 20020), "WayID 1/3 的 SiegeVehiclesID=20020");
        assertEquals(2, countByNpcType(session, 20021), "WayID 2/4 的 SiegeVehiclesID=20021");
        // C++ 工程车分支：times 归零、pos 不动
        assertEquals(0, system.getSolderBornTimes(1));
        assertEquals(0, system.getSolderBornPos(1));
    }

    @Test
    @DisplayName("建战阶段已耗尽首兵 CD 时，进入 Playing 后应重新起算 BatmanDelay（C++ m_bIsCanRushNpc）")
    void rushGateShouldRebaseCdWhenPreparePhaseConsumedFirstDelay() {
        BattleSession session = newSession(9105L);
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);
        system.initSolderBorn(MAP_ID);
        long cd = system.getSolderNextBornCdMillis();

        // 模拟选人/加载耗时 60s：首次 tick 时首兵 CD 早已过期
        long firstTick = cd + 60_000L;
        system.processSolderBorn(firstTick);
        assertTrue(solderNpcs(session).isEmpty(), "进入 Playing 后应再等一个 BatmanDelay，不能开局就有小兵");
        assertEquals(firstTick + 15000L, system.getSolderNextBornCdMillis());

        system.processSolderBorn(firstTick + 15000L);
        assertEquals(4, solderNpcs(session).size(), "重新起算的 15s 到点后四条兵线各出一只");
    }

    @Test
    @DisplayName("引导战斗走 CSSGuideBattle::OnBornNPCFunc 覆盖版本，不自动出兵线小兵")
    void guideBattleShouldNotSpawnLaneSolders() {
        BattleComponent component =
            BattleSessions.createComponent(9104L, "guide-solder-wave", SceneBattleType.GUIDE1);
        GuideBattleSession session = (GuideBattleSession) component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setMapBaseConfig(new MapBaseConfigManager());
        component.configLookupImpl().setAltarBornNpcConfig(new AltarBornNpcConfigManager());
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);

        system.initSolderBorn(MAP_ID);
        system.processSolderBorn(system.getSolderNextBornCdMillis() + 60_000);
        assertTrue(solderNpcs(session).isEmpty(), "引导战斗不应自动出兵线小兵");
    }

    /**
     * 2026-10-28 units=0 回归：battleId 是毫秒时间戳，低 32 位的 bit31 置位时
     * {@code (battleId << 32)} 会把符号位带上，objguid 变负数后被 registerUnit 全部丢弃。
     */
    @Test
    @DisplayName("battleId 低 32 位符号位置位时 objguid 仍为正，四条兵线小兵仍能落盘")
    void solderShouldSpawnWhenBattleIdHighBitSetsSignBit() {
        // 2026-10-28 10:07 实测 battleId：低 32 位 = 2151820810 > 2^31
        long boundaryBattleId = 1793153183242L;
        assertTrue((boundaryBattleId & 0x80000000L) != 0L, "用例前提：该 battleId 会命中符号位" +
            "（每 2^31 ms 翻转一次，约 24.86 天）");

        BattleSession session = newSession(boundaryBattleId);
        BattleSpawnSystem system = new BattleSpawnSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getPlayerRegistry(), session.getUnitRegistry(),
                SceneFunctionSwitchTestSupport.allEnabled(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new AbsorbFpChangeService(new GameUnitWriteDao(
                                        new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(), new GameUnitTableDao()),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new GameObjectCampService(),
                    new NpcWriteDao(), BattleValueFactoryServices.DAO);
        system.initSolderBorn(MAP_ID);

        long cd = system.getSolderNextBornCdMillis();
        system.processSolderBorn(cd - 1);
        assertTrue(solderNpcs(session).isEmpty(), "未到首兵延迟不出兵");

        system.processSolderBorn(cd);
        List<NPC> born = solderNpcs(session);
        assertEquals(4, born.size(), "四条兵线各出一只");
        for (NPC npc : born) {
            assertTrue(npc.getObjectId() > 0L, "objguid 必须为正，否则 registerUnit 会丢弃：" + npc.getObjectId());
        }
        // CD 必须被推进，否则下一 tick 会重入出兵逻辑刷屏
        assertEquals(cd + 1000L, system.getSolderNextBornCdMillis(), "出兵后 CD 走 SingleBatmanInterval");
    }
}
