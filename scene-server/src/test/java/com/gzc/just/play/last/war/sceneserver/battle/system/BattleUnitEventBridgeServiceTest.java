package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleUnitEventBridgeService 统一收口单位事件副作用")
class BattleUnitEventBridgeServiceTest {

    @Mock
    private BattleSession session;
    @Mock
    private BattleNotifyService notifyService;
    @Mock
    private BattleSpawnSystem spawnSystem;
    @Mock
    private GuideBattleEventRule guideBattleEventRule;

    private BattleUnitEventBridgeService service;
    private Map<Long, BattleUserInfo> statsByUserId;

    @BeforeEach
    void setUp() {
        service = new BattleUnitEventBridgeService(session, notifyService, spawnSystem);
        statsByUserId = new HashMap<>();
        service.setPlayerBattleStatsProvider(statsByUserId::get);
    }

    @Test
    @DisplayName("英雄死亡应回写引导规则、BattleUserInfo 死亡统计并广播 HP=0")
    void heroDeadShouldClearGuideRuleSyncStatsAndBroadcastZeroHp() {
        when(session.getGuideBattleEventRuleIfPresent()).thenReturn(guideBattleEventRule);
        when(session.resolvePlayerGuidByHeroObjGuid(42001L)).thenReturn(1L);
        BattleUserInfo heroStats = createStats(1L);
        statsByUserId.put(1L, heroStats);

        GameUnit hero = mock(GameUnit.class);
        when(hero.isHero()).thenReturn(true);
        when(hero.getObjectId()).thenReturn(42001L);
        when(hero.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);

        GameUnitListener listener = service.createListener(42001L);
        listener.onDead(hero);

        verify(guideBattleEventRule).onHeroDead(42001L);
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
        when(altarSoldier.isHero()).thenReturn(false);
        when(altarSoldier.getBelongAltar()).thenReturn(99);
        when(altarSoldier.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(altarSoldier);
        verify(spawnSystem).onAltarBornSoldierDead(altarSoldier);

        NPC altarBuilding = mock(NPC.class);
        when(altarBuilding.isHero()).thenReturn(false);
        when(altarBuilding.getBelongAltar()).thenReturn(0);
        when(altarBuilding.isAltarBuildingForIcon()).thenReturn(true);
        when(altarBuilding.getObjectId()).thenReturn(21019L);
        when(altarBuilding.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(altarBuilding);
        verify(spawnSystem).removeAltarBornSoldierState(21019);

        NPC wildMonster = mock(NPC.class);
        when(wildMonster.isHero()).thenReturn(false);
        when(wildMonster.getBelongAltar()).thenReturn(0);
        when(wildMonster.isAltarBuildingForIcon()).thenReturn(false);
        when(wildMonster.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(wildMonster.getLastHpChangeReason()).thenReturn(GSToGC.HPMPChangeReason.NormalHurt);
        listener.onDead(wildMonster);
        verify(spawnSystem).onWildMonsterDead(wildMonster);

        verify(notifyService, times(3)).broadcastHpChange(43001L, 0, GSToGC.HPMPChangeReason.NormalHurt);
    }

    @Test
    @DisplayName("伤害恢复回蓝与复活应统一同步 BattleUserInfo 并广播 HP/MP")
    void hpMpEventsShouldSyncStatsAndBroadcastCurrentState() {
        when(session.resolvePlayerGuidByHeroObjGuid(44001L)).thenReturn(2L);
        BattleUserInfo heroStats = createStats(2L);
        statsByUserId.put(2L, heroStats);

        GameUnit unit = mock(GameUnit.class);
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

        verify(notifyService).broadcastHpChange(44001L, 345, GSToGC.HPMPChangeReason.NormalHurt);
        verify(notifyService).broadcastHpChange(44001L, 420, GSToGC.HPMPChangeReason.RecoverHurt);
        verify(notifyService).broadcastHpChange(44001L, 500, GSToGC.HPMPChangeReason.RecoverHurt);
        verify(notifyService).broadcastMpChange(44001L, 67, GSToGC.HPMPChangeReason.RecoverHurt);
        verify(notifyService).broadcastMpChange(44001L, 80, GSToGC.HPMPChangeReason.RecoverHurt);
        assertEquals(500, heroStats.getCurrentHealth());
        assertTrue(heroStats.isAlive());
    }

    @Test
    @DisplayName("击杀事件应统一同步 BattleUserInfo 击杀统计")
    void killAchievedShouldSyncBattleUserKillStats() {
        when(session.resolvePlayerGuidByHeroObjGuid(55001L)).thenReturn(3L);
        BattleUserInfo killerStats = createStats(3L);
        statsByUserId.put(3L, killerStats);

        GameUnit attacker = mock(GameUnit.class);
        when(attacker.getObjectId()).thenReturn(55001L);

        GameUnitListener listener = service.createListener(55001L);
        listener.onKillAchieved(attacker, mock(GameUnit.class));

        assertEquals(1, killerStats.getKills());
        verify(notifyService, never()).broadcastHpChange(55001L, 0, GSToGC.HPMPChangeReason.NormalHurt);
    }

    private BattleUserInfo createStats(long userId) {
        BattleUserInfo stats = new BattleUserInfo(userId, 1000L + userId, "u" + userId);
        stats.setCurrentHealth(1000);
        stats.setAlive(true);
        return stats;
    }
}
