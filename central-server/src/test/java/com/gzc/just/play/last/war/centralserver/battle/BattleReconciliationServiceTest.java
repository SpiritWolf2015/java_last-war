package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleStatus;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleReconciliationService：SS 对账续号与孤儿战斗清理")
class BattleReconciliationServiceTest {

    private BattleIdGenerator generator;

    private BattleManager battleManager;

    private BattleReconciliationService service;

    @BeforeEach
    void setUp() {
        generator = new BattleIdGenerator();
        battleManager = mock(BattleManager.class);
        service = new BattleReconciliationService();
        inject(service, "battleIdGenerator", generator);
        inject(service, "battleManager", battleManager);
    }

    @Test
    @DisplayName("差集战斗被清除，playbattle 中的战斗保留")
    void orphanBattlesRemovedAliveBattlesKept() {
        when(battleManager.getBattleIds()).thenReturn(Set.of(7L, 8L));
        when(battleManager.getBattle(7L)).thenReturn(battleOwnedBy(7L, 3));
        when(battleManager.removeOrphanBattle(7L)).thenReturn(true);

        service.reconcile(List.of(8L), 500L, 3);

        verify(battleManager).removeOrphanBattle(7L);
        verify(battleManager, never()).removeOrphanBattle(8L);
    }

    @Test
    @DisplayName("maxbattleid 拉高发号器，后续发号大于上报值")
    void maxBattleIdRaisesGenerator() {
        when(battleManager.getBattleIds()).thenReturn(Set.of());

        service.reconcile(List.of(), 500L, 3);

        assertEquals(500L, generator.current());
        assertEquals(501L, generator.next(), "续号后发出的新号大于上报值");
    }

    @Test
    @DisplayName("上报值小于当前计数时不回退")
    void smallerMaxBattleIdDoesNotRewind() {
        when(battleManager.getBattleIds()).thenReturn(Set.of());
        generator.next();
        generator.next();
        generator.next();

        service.reconcile(List.of(), 1L, 3);

        assertEquals(3L, generator.current(), "更小的上报值不回退计数");
    }

    @Test
    @DisplayName("真实 BattleManager：removeOrphanBattle 清表并解除玩家归属，且不通知 SceneServer")
    void removeOrphanBattleCleansOwnership() {
        BattleManager manager = new BattleManager();
        Battle battle = new Battle();
        battle.setBattleId(9001L);
        battle.setStatus(BattleStatus.STARTED);
        battle.addPlayer(101L);
        battle.addPlayer(202L);

        Map<Long, Battle> battleMap = getField(manager, "battleMap");
        Map<Long, Long> userToBattleId = getField(manager, "userToBattleId");
        battleMap.put(9001L, battle);
        userToBattleId.put(101L, 9001L);
        userToBattleId.put(202L, 9001L);

        assertTrue(manager.removeOrphanBattle(9001L));
        assertNull(battleMap.get(9001L), "孤儿战斗从 CS 战斗表移除");
        assertFalse(userToBattleId.containsKey(101L), "玩家归属解除");
        assertFalse(userToBattleId.containsKey(202L), "玩家归属解除");
        assertFalse(manager.removeOrphanBattle(9001L), "重复清除返回 false");
    }

    @Test
    @DisplayName("只清上报方 SS 名下的孤儿，其它 SS 的战斗保留")
    void onlyReportersOwnBattlesAreCleaned() {
        when(battleManager.getBattleIds()).thenReturn(Set.of(7L, 9L));
        when(battleManager.getBattle(7L)).thenReturn(battleOwnedBy(7L, 3));
        when(battleManager.getBattle(9L)).thenReturn(battleOwnedBy(9L, 4));
        when(battleManager.removeOrphanBattle(7L)).thenReturn(true);

        service.reconcile(List.of(), 500L, 3);

        verify(battleManager).removeOrphanBattle(7L);
        verify(battleManager, never()).removeOrphanBattle(9L);
    }

    @Test
    @DisplayName("上报方身份未知时不清理任何战斗（漏删优于误删），但仍续号")
    void unknownReporterSkipsOrphanCleanup() {
        service.reconcile(List.of(), 500L, null);

        verify(battleManager, never()).removeOrphanBattle(7L);
        assertEquals(500L, generator.current(), "续号仍生效");
    }

    @Test
    @DisplayName("战斗归属未登记时该战斗被跳过")
    void battleWithoutOwnerIsSkipped() {
        when(battleManager.getBattleIds()).thenReturn(Set.of(7L));
        when(battleManager.getBattle(7L)).thenReturn(battleOwnedBy(7L, null));

        service.reconcile(List.of(), 500L, 3);

        verify(battleManager, never()).removeOrphanBattle(7L);
    }

    private static Battle battleOwnedBy(long battleId, Integer ssId) {
        Battle battle = new Battle();
        battle.setBattleId(battleId);
        battle.setStatus(BattleStatus.STARTED);
        battle.setSsId(ssId);
        return battle;
    }

    @SuppressWarnings("unchecked")
    private static <T> T getField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get field: " + fieldName, e);
        }
    }

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }
}
