package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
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
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchTestSupport;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * 小兵「血量可见」与「沿兵线推进」的定向回归。
 *
 * <p>对应两条 C++ 语义：
 * <ul>
 *   <li>{@code CSSNPC::LoadNPCCfg -> CSSGUParameterMgr::AddBaseGroup}：MaxHP/MoveSpeed 取 NPCCfg 的
 *       {@code SFightProperty}，出生时 CurHP = MaxHP（Java 侧曾硬编码 1000 / speed=4）。</li>
 *   <li>{@code CSSNPC::OnAppearInSight -> CSSGameUnit::SendHPMPMsg}：出现时紧随 GOAppear 下发
 *       NotifyHPInfo(curhp, maxhp)；客户端 {@code HpMax} 只在这条消息里赋值，缺了血条就是空的。</li>
 * </ul>
 */
@DisplayName("小兵血量与兵线推进（对齐 C++ AddBaseGroup / SendHPMPMsg）")
class SolderBornHpAndMoveTest {

    private static final int MAP_ID = 1001;

    /** C++ NPCCfg.xml：小兵 n32MoveSpeed=590，20010/20012 的 n32MaxHP=340。 */
    private static final int NPC_MOVE_SPEED = 590;

    private static final int NPC_MAX_HP = 340;

    private static BattleSession newSession(long battleId) {
        BattleComponent component =
            BattleSessions.createComponent(battleId, "solder-hp-move-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setMapBaseConfig(new MapBaseConfigManager());
        component.configLookupImpl().setAltarBornNpcConfig(new AltarBornNpcConfigManager());
        registerSolderNpcCfg(session, 20010);
        registerSolderNpcCfg(session, 20011);
        registerSolderNpcCfg(session, 20012);
        registerSolderNpcCfg(session, 20013);
        return session;
    }

    /**
     * 注册小兵配置：{@code baseFp} 是 C++ {@code SFightProperty} 的内存镜像，
     * 下标 4 = n32MoveSpeed、下标 7 = n32MaxHP（见 {@code CsCfgCodecs#putFightProperty}）。
     */
    private static void registerSolderNpcCfg(BattleSession session, int npcTypeId) {
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = 2;
        cfg.baseFp = new int[20];
        cfg.baseFp[4] = NPC_MOVE_SPEED;
        cfg.baseFp[7] = NPC_MAX_HP;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(npcTypeId, cfg);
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

    private static List<NPC> spawnFirstWave(BattleSession session) {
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
        // 首次 tick 只重挂首兵 CD（对齐 C++ m_bIsCanRushNpc），不出兵；第二次到点才出兵
        system.processSolderBorn(system.getSolderNextBornCdMillis() - 1);
        system.processSolderBorn(system.getSolderNextBornCdMillis());
        List<NPC> born = solderNpcs(session);
        assertFalse(born.isEmpty(), "四条兵线应各出一只");
        return born;
    }

    @Test
    @DisplayName("小兵出生后血量取 NPCCfg 的 n32MaxHP，不再是无配置的硬编码值")
    void solderShouldBornWithConfiguredMaxHp() {
        BattleSession session = newSession(9201L);
        List<NPC> born = spawnFirstWave(session);

        for (NPC npc : born) {
            assertEquals(NPC_MAX_HP, npc.getMaxHealth(), "MaxHP 应取 NPCCfg.n32MaxHP");
            assertEquals(NPC_MAX_HP, npc.getCurrentHealth(), "出生时 CurHP 初始化为 MaxHP");
            assertTrue(npc.getCurrentHealth() > 0, "currentHealth 必须大于 0，否则血条为空");
        }
    }

    @Test
    @DisplayName("小兵出生后移动速度取 NPCCfg 的 n32MoveSpeed")
    void solderShouldBornWithConfiguredMoveSpeed() {
        BattleSession session = newSession(9202L);
        List<NPC> born = spawnFirstWave(session);

        for (NPC npc : born) {
            assertEquals(NPC_MOVE_SPEED, (int) QuerySupport.unitQuery().getMoveSpeed(npc),
                "生效移动速度应取 NPCCfg.n32MoveSpeed");
        }
    }

    @Test
    @DisplayName("单位出现时紧随 GOAppear 下发 NotifyHPInfo，GOAppear.hp 与 maxhp 均大于 0")
    void appearShouldSendHpInfoWithPositiveMaxHp() {
        BattleSession session = newSession(9203L);
        List<NPC> born = spawnFirstWave(session);
        NPC npc = born.get(0);

        List<GSToGC.GOAppear> appears = new ArrayList<>();
        List<GSToGC.NotifyHPInfo> hpInfos = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            try {
                if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    appears.add(GSToGC.GOAppear.parseFrom(payload));
                } else if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE) {
                    hpInfos.add(GSToGC.NotifyHPInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        session.getCapabilityBundle().getSightSystem().getSightNotifyService()
            .sendUnitAppear(1L, npc, System.currentTimeMillis(), false);

        assertEquals(1, appears.size(), "应下发一条 GOAppear");
        GSToGC.GOAppear.AppearInfo info = appears.get(0).getInfo(0);
        assertTrue(info.getHp() > 0, "GOAppear.hp 必须大于 0");

        assertEquals(1, hpInfos.size(), "必须随 GOAppear 下发 NotifyHPInfo（客户端 HpMax 只在这里赋值）");
        GSToGC.NotifyHPInfo.HPInfo hp = hpInfos.get(0).getHpinfo(0);
        assertEquals(npc.getObjectId(), hp.getGuid());
        assertTrue(hp.getMaxhp() > 0, "maxhp 必须大于 0，否则客户端血条恒为空");
        assertEquals(npc.getCurrentHealth(), hp.getCurhp());
        assertEquals(npc.getMaxHealth(), hp.getMaxhp());
    }

    @Test
    @DisplayName("兵线小兵在若干 tick 后应沿兵线显著前进，而不是原地踏步")
    void solderShouldAdvanceAlongLaneAfterTicks() {
        BattleSession session = newSession(9204L);
        List<NPC> born = spawnFirstWave(session);

        NPC npc = born.stream()
            .filter(n -> n.getNpcTypeId() == 20010)
            .findFirst()
            .orElseThrow(() -> new AssertionError("Expected 20010 soldiers"));
        List<Position> path = new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).getOccupyPath(npc);
        assertFalse(path.isEmpty(), "小兵应挂上兵线路径");

        Position startPos = new Position(npc.getPosX(), npc.getPosY(), npc.getPosZ());
        // 兵线是折线（会先绕出高地再折向敌方基地），不能拿「到终点的直线距离」判断前进，
        // 改为看「是否已经走到第 3 个路径点附近」+「累计位移」。
        Position third = path.get(3);
        double minDistToThird = Double.MAX_VALUE;

        // 20Hz 主循环：跑 10 秒（200 tick）
        long now = System.currentTimeMillis();
        for (int i = 0; i < 200; i++) {
            now += 50;
            QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, now, 50);
            minDistToThird = Math.min(minDistToThird,
                Math.hypot(third.getX() - npc.getPosX(), third.getZ() - npc.getPosZ()));
        }

        double moved = Math.hypot(npc.getPosX() - startPos.getX(), npc.getPosZ() - startPos.getZ());
        assertTrue(moved > 1000.0,
            "10 秒内应沿兵线显著前进，实际只移动了 " + moved);
        assertTrue(minDistToThird < 100.0,
            "10 秒内应至少走到兵线第 3 个路径点（约 3.7k 单位），实际最近距离 " + minDistToThird);
    }
}
