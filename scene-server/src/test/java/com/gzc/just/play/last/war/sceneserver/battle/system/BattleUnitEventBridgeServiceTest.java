package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcTypeConfigStub;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleUnitEventBridgeService 统一收口单位事件副作用")
class BattleUnitEventBridgeServiceTest {

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession session;

    @Mock
    private BattleNotifyService notifyService;

    @Mock
    private BattleSpawnSystem spawnSystem;

    @Mock
    private GuideKillNotifyService guideKillNotify;

    private BattleUnitEventBridgeService service;

    private Map<Long, BattleUserInfo> statsByUserId;

    @BeforeEach
    void setUp() {
        service = new BattleUnitEventBridgeService(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(), notifyService, guideKillNotify, spawnSystem,
                QuerySupport.access(), new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                    new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO), BattleUserInfoServices.DAO);
        statsByUserId = new HashMap<>();
        service.setPlayerBattleStatsProvider(statsByUserId::get);
    }

    @Test
    @DisplayName("英雄死亡应回写引导规则、BattleUserInfo 死亡统计并广播 HP=0")
    void heroDeadShouldClearGuideRuleSyncStatsAndBroadcastZeroHp() {
        when(session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(42001L)).thenReturn(1L);

        BattleUserInfo heroStats = createStats(1L);
        statsByUserId.put(1L, heroStats);

        Hero hero = mock(Hero.class);
        lenient().when(hero.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(hero.getObjectId()).thenReturn(42001L);
        when(hero.getUserId()).thenReturn(1L);
        when(hero.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);

        GameUnitListener listener = service.createListener(42001L);
        listener.onDead(hero, null);

        verify(session.getCapabilityBundle()).onGuideHeroDead(42001L);
        verify(notifyService).notifyHeroRebornTimes(1L, hero, 0, true);
        verify(notifyService).notifyCurDeadTimes(42001L, 1, 0, 0, 0L);
        verify(notifyService).broadcastHpChange(42001L, 0, GSToGC.HPMPChangeReason.NormalHurt);

        assertEquals(0, heroStats.getCurrentHealth());
        assertFalse(heroStats.isAlive());
        assertEquals(1, heroStats.getDeaths());
    }

    @Test
    @DisplayName("NPC 死亡应按祭坛兵/祭坛建筑/野怪分别回写 spawn 运行态")
    void npcDeadShouldWriteBackSpawnRuntime() {
        GameUnitListener listener = service.createListener(43001L);

        NPC altarSoldier = mock(NPC.class);
        lenient().when(altarSoldier.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(altarSoldier.getBelongAltar()).thenReturn(99);

        when(altarSoldier.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(altarSoldier, null);
        verify(spawnSystem).onAltarBornSoldierDead(altarSoldier);

        NPC altarBuilding = mock(NPC.class);
        NpcTypeConfigStub.stubAltarBuilding(altarBuilding);

        when(altarBuilding.getObjectId()).thenReturn(21019L);
        when(altarBuilding.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(altarBuilding, null);
        verify(spawnSystem).removeAltarBornSoldierState(21019);

        NPC wildMonster = mock(NPC.class);
        lenient().when(wildMonster.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(wildMonster.getBelongAltar()).thenReturn(0);

        when(wildMonster.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(wildMonster.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(wildMonster, null);
        verify(spawnSystem).onWildMonsterDead(wildMonster);

        verify(notifyService, times(3)).broadcastHpChange(43001L, 0, GSToGC.HPMPChangeReason.NormalHurt);
    }

    @Test
    @DisplayName("伤害恢复回蓝与复活应统一同步 BattleUserInfo 并广播 HP/MP")
    void hpMpEventsShouldSyncStatsAndBroadcastCurrentState() {
        when(session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(44001L)).thenReturn(2L);
        BattleUserInfo heroStats = createStats(2L);
        statsByUserId.put(2L, heroStats);

        GameUnit unit = mock(GameUnit.class);
        lenient().when(unit.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(unit.getObjectId()).thenReturn(44001L);
        when(unit.isDead()).thenReturn(false);
        when(unit.getCurrentHealth()).thenReturn(345, 420, 500);
        when(unit.getCurrentMana()).thenReturn(67, 80);
        when(unit.getLastHpChangeReason()).thenReturn(
                GSToGC.HPMPChangeReason.NormalHurt,
                GSToGC.HPMPChangeReason.RecoverHurt,
                GSToGC.HPMPChangeReason.RecoverHurt);
        when(unit.getLastMpChangeReason()).thenReturn(
                GSToGC.HPMPChangeReason.RecoverHurt,
                GSToGC.HPMPChangeReason.RecoverHurt);

        GameUnitListener listener = service.createListener(44001L);
        listener.onDamageTaken(unit, 120);
        listener.onHealthRestored(unit, 80);
        listener.onManaRestored(unit, 30);
        listener.onRevived(unit);

        verify(session.getCapabilityBundle()).sendMsgToAllWatcher(eq(44001L),
                argThat(msg -> msg instanceof GSToGC.HPChange hp
                        && hp.getGuid() == 44001L
                        && hp.getHp() == 345
                        && hp.getReason() == GSToGC.HPMPChangeReason.NormalHurt),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE));
        verify(session.getCapabilityBundle()).sendMsgToAllWatcher(eq(44001L),
                argThat(msg -> msg instanceof GSToGC.HPChange hp
                        && hp.getGuid() == 44001L
                        && hp.getHp() == 420
                        && hp.getReason() == GSToGC.HPMPChangeReason.RecoverHurt),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE));
        verify(session.getCapabilityBundle()).sendMsgToAllWatcher(eq(44001L),
                argThat(msg -> msg instanceof GSToGC.MpChange mp
                        && mp.getGuid() == 44001L
                        && mp.getMp() == 67
                        && mp.getReason() == GSToGC.HPMPChangeReason.RecoverHurt),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE));
        verify(notifyService).broadcastHpChange(44001L, 500, GSToGC.HPMPChangeReason.RecoverHurt);
        verify(notifyService).broadcastMpChange(44001L, 80, GSToGC.HPMPChangeReason.RecoverHurt);
        assertEquals(500, heroStats.getCurrentHealth());
        assertTrue(heroStats.isAlive());
    }

    @Test
    @DisplayName("击杀英雄事件应统一同步 BattleUserInfo 击杀统计")
    void killAchievedShouldSyncBattleUserKillStats() {
        when(session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(55001L)).thenReturn(3L);
        BattleUserInfo killerStats = createStats(3L);
        statsByUserId.put(3L, killerStats);

        Hero attacker = mock(Hero.class);
        lenient().when(attacker.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(attacker.getObjectId()).thenReturn(55001L);

        Hero victim = mock(Hero.class);
        lenient().when(victim.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));

        GameUnitListener listener = service.createListener(55001L);

        listener.onKillAchieved(attacker, victim);

        assertEquals(1, killerStats.getKills());
        verify(notifyService).notifyHeroKills(55001L, 1);
        verify(notifyService, never()).broadcastHpChange(55001L, 0, GSToGC.HPMPChangeReason.NormalHurt);
    }

    @Test
    @DisplayName("击杀 NPC 时应区分英雄击杀、拆塔和补刀统计")
    void killAchievedShouldTrackDestroyBuildingAndLastHitSeparately() {
        when(session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(55011L)).thenReturn(11L);
        BattleUserInfo killerStats = createStats(11L);
        statsByUserId.put(11L, killerStats);

        Hero killer = mock(Hero.class);
        lenient().when(killer.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(killer.getObjectId()).thenReturn(55011L);

        NPC building = mock(NPC.class);
        lenient().when(building.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(building.getObjectType()).thenReturn(GameObjectType.BUILDING);

        NPC laneSoldier = mock(NPC.class);
        lenient().when(laneSoldier.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(laneSoldier.getObjectType()).thenReturn(GameObjectType.SOLDIER);
        when(laneSoldier.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        NPC wildMonster = mock(NPC.class);
        lenient().when(wildMonster.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(wildMonster.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(wildMonster.getCamp()).thenReturn(GameObjectCamp.ALL_ENEMY);

        GameUnitListener listener = service.createListener(55011L);
        listener.onKillAchieved(killer, building);
        listener.onKillAchieved(killer, laneSoldier);
        listener.onKillAchieved(killer, wildMonster);

        assertEquals(0, killerStats.getKills());
        assertEquals(1, killerStats.getDestroyBuildingCount());
        assertEquals(1, killerStats.getLastHitCount());
    }

    @Test
    @DisplayName("击杀英雄事件应按 10 秒窗口统计助攻并支持召唤物归属主人英雄")
    void killAchievedShouldGrantAssistToRecentDamagersExceptKiller() {

        long killerHeroObjGuid = 55001L;
        long assistHeroObjGuid = 55002L;
        long summonObjGuid = 66001L;
        long summonOwnerHeroObjGuid = 55003L;
        long victimObjGuid = 77001L;

        when(session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(killerHeroObjGuid)).thenReturn(3L);
        BattleUserInfo killerStats = createStats(3L);
        statsByUserId.put(3L, killerStats);

        Hero killer = mock(Hero.class);
        lenient().when(killer.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(killer.getObjectId()).thenReturn(killerHeroObjGuid);

        Hero assistHero = mock(Hero.class);
        lenient().when(assistHero.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(assistHero.getObjectId()).thenReturn(assistHeroObjGuid);

        Hero summonOwnerHero = mock(Hero.class);
        lenient().when(summonOwnerHero.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(summonOwnerHero.getObjectId()).thenReturn(summonOwnerHeroObjGuid);

        NPC summon = mock(NPC.class);
        lenient().when(summon.getBattleSession()).thenReturn(mock(BattleCapabilityBundle.class));
        when(summon.getMasterGuid()).thenReturn(summonOwnerHeroObjGuid);

        Hero victim = mock(Hero.class);
        BattleCapabilityBundle behaviorAccess = mock(BattleCapabilityBundle.class);
        when(victim.getBattleSession()).thenReturn(behaviorAccess);
        when(victim.getObjectId()).thenReturn(victimObjGuid);
        when(behaviorAccess.getRecentAttackerObjGuidsForAssist(eq(victim), eq(10_000L), anyLong()))
            .thenReturn(Set.of(killerHeroObjGuid, assistHeroObjGuid, summonObjGuid));

        when(session.getCapabilityBundle().getUnit(killerHeroObjGuid)).thenReturn(killer);
        when(session.getCapabilityBundle().getUnit(assistHeroObjGuid)).thenReturn(assistHero);
        when(session.getCapabilityBundle().getUnit(summonObjGuid)).thenReturn(summon);
        when(session.getCapabilityBundle().getUnit(summonOwnerHeroObjGuid)).thenReturn(summonOwnerHero);

        GameUnitListener listener = service.createListener(killerHeroObjGuid);
        listener.onKillAchieved(killer, victim);

        assertEquals(1, killerStats.getKills());
        verify(session.getCapabilityBundle()).addHeroAssist(assistHeroObjGuid);
        verify(session.getCapabilityBundle()).addHeroAssist(summonOwnerHeroObjGuid);
        verify(session.getCapabilityBundle(), never()).addHeroAssist(killerHeroObjGuid);
        verify(behaviorAccess).clearRecentDamageTakenRecords(victim);
    }

    private BattleUserInfo createStats(long userId) {

        BattleUserInfo stats = new BattleUserInfo(userId, 1000L + userId, "u" + userId);
        stats.setCurrentHealth(1000);
        stats.setAlive(true);
        return stats;
    }
}
