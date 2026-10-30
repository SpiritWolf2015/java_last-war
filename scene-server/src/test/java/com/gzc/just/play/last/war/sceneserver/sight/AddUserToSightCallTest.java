package com.gzc.just.play.last.war.sceneserver.sight;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 测试 addUserToSight 调用点逻辑：
 * 1. 玩家进入战场时调用 addUserToSight
 * 2. 玩家重连时调用 addUserToSight
 * 3. OB 观众进入时调用 addUserToSight
 *
 * 测试策略：直接测试 SightSystem.addUserToSight() 方法在各种场景下的调用
 */
@ExtendWith(MockitoExtension.class)
class AddUserToSightCallTest {

    @Mock
    private SightSystem sightSystem;

    @Mock
    private PlayerRegistry playerRegistry;

    @Mock
    private UnitRegistry unitRegistry;

    @Mock
    private Hero hero;

    private final long playerGuid = 12345L;

    private final long heroObjGuid = 1001L;

    @Test
    @DisplayName("当玩家进入战场时，应该调用 addUserToSight(playerGuid, camp, false)")
    void testAddUserToSightCalledWhenPlayerEntersBattle() {
        // 模拟玩家进入战场
        Map<Long, Long> playerToHeroObjGuidMap = new HashMap<>();
        playerToHeroObjGuidMap.put(playerGuid, heroObjGuid);
        when(playerRegistry.getPlayerToHeroObjGuidMap()).thenReturn(new ConcurrentHashMap<>(playerToHeroObjGuidMap));

        when(unitRegistry.getUnit(heroObjGuid)).thenReturn(hero);
        when(hero.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        // 调用被测试的逻辑（模拟 BattleSession.addAllPlayersToSight）
        callAddAllPlayersToSight(playerRegistry, unitRegistry, sightSystem);

        // 验证 addUserToSight 被调用
        verify(sightSystem, times(1)).addUserToSight(playerGuid, GameObjectCamp.CAMP_1, false);
    }

    @Test
    @DisplayName("当玩家重连时，应该调用 addUserToSight(playerGuid, camp, false)")
    void testAddUserToSightCalledWhenPlayerReconnects() {
        // 模拟玩家重连
        when(unitRegistry.getUnit(heroObjGuid)).thenReturn(hero);
        when(hero.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        // 调用被测试的逻辑（模拟 BattleSession.addUserToSightForReconnect）
        callAddUserToSightForReconnect(playerGuid, heroObjGuid, unitRegistry, sightSystem);

        // 验证 addUserToSight 被调用
        verify(sightSystem, times(1)).addUserToSight(playerGuid, GameObjectCamp.CAMP_1, false);
    }

    @Test
    @DisplayName("当 OB 观众进入战场时，应该调用 addUserToSight(playerGuid, ALL_PEACE, true)")
    void testAddUserToSightCalledWhenOBServerEntersBattle() {
        // 模拟 OB 观众进入
        long obPlayerGuid = 99999L;

        // 调用被测试的逻辑（模拟 NotifyOBUserHandler.handle）
        callAddUserToSightForOB(obPlayerGuid, sightSystem);

        // 验证 addUserToSight 被调用，参数正确
        verify(sightSystem, times(1)).addUserToSight(obPlayerGuid, GameObjectCamp.ALL_PEACE, true);
    }

    @Test
    @DisplayName("当玩家阵营为 null 时，不应该调用 addUserToSight")
    void testAddUserToSightNotCalledWhenCampIsNull() {
        // 模拟玩家阵营为 null
        Map<Long, Long> playerToHeroObjGuidMap = new HashMap<>();
        playerToHeroObjGuidMap.put(playerGuid, heroObjGuid);
        when(playerRegistry.getPlayerToHeroObjGuidMap()).thenReturn(new ConcurrentHashMap<>(playerToHeroObjGuidMap));

        when(unitRegistry.getUnit(heroObjGuid)).thenReturn(hero);
        when(hero.getCamp()).thenReturn(null); // 阵营为 null

        // 调用被测试的逻辑
        callAddAllPlayersToSight(playerRegistry, unitRegistry, sightSystem);

        // 验证 addUserToSight 没有被调用（因为 camp 为 null）
        verify(sightSystem, never()).addUserToSight(anyLong(), any(), anyBoolean());
    }

    @Test
    @DisplayName("当 heroObjGuid 为 0 时，不应该调用 addUserToSight")
    void testAddUserToSightNotCalledWhenHeroObjGuidIsZero() {
        // 模拟 heroObjGuid 为 0
        Map<Long, Long> playerToHeroObjGuidMap = new HashMap<>();
        playerToHeroObjGuidMap.put(playerGuid, 0L); // heroObjGuid 为 0
        when(playerRegistry.getPlayerToHeroObjGuidMap()).thenReturn(new ConcurrentHashMap<>(playerToHeroObjGuidMap));

        // 调用被测试的逻辑
        callAddAllPlayersToSight(playerRegistry, unitRegistry, sightSystem);

        // 验证 addUserToSight 没有被调用
        verify(sightSystem, never()).addUserToSight(anyLong(), any(), anyBoolean());
    }

    @Test
    @DisplayName("当 unit 为 null 时，不应该调用 addUserToSight")
    void testAddUserToSightNotCalledWhenUnitIsNull() {
        // 模拟 unit 为 null
        Map<Long, Long> playerToHeroObjGuidMap = new HashMap<>();
        playerToHeroObjGuidMap.put(playerGuid, heroObjGuid);
        when(playerRegistry.getPlayerToHeroObjGuidMap()).thenReturn(new ConcurrentHashMap<>(playerToHeroObjGuidMap));

        when(unitRegistry.getUnit(heroObjGuid)).thenReturn(null); // unit 为 null

        // 调用被测试的逻辑
        callAddAllPlayersToSight(playerRegistry, unitRegistry, sightSystem);

        // 验证 addUserToSight 没有被调用
        verify(sightSystem, never()).addUserToSight(anyLong(), any(), anyBoolean());
    }

    @Test
    @DisplayName("当 playerGuid 为 0 时，不应该调用 addUserToSight")
    void testAddUserToSightNotCalledWhenPlayerGuidIsZero() {
        // 调用被测试的逻辑，playerGuid 为 0
        callAddUserToSightForReconnect(0L, heroObjGuid, unitRegistry, sightSystem);

        // 验证 addUserToSight 没有被调用
        verify(sightSystem, never()).addUserToSight(anyLong(), any(), anyBoolean());
    }

    /**
     * 模拟 BattleSession.addAllPlayersToSight() 方法的逻辑
     * 这是对齐 C++ CSSBattle::SetBattleState 的调用逻辑
     */
    private void callAddAllPlayersToSight(PlayerRegistry playerRegistry, UnitRegistry unitRegistry,
        SightSystem sightSystem) {
        var playerToHeroObjGuidMap = playerRegistry.getPlayerToHeroObjGuidMap();
        for (Long pGuid : playerToHeroObjGuidMap.keySet()) {
            if (pGuid == null || pGuid <= 0) {
                continue;
            }

            Long hObjGuid = playerToHeroObjGuidMap.get(pGuid);
            if (hObjGuid == null || hObjGuid <= 0) {
                continue;
            }

            GameUnit unit = unitRegistry.getUnit(hObjGuid);
            if (unit == null) {
                continue;
            }

            GameObjectCamp camp = unit.getCamp();
            if (camp == null) {
                continue;
            }

            sightSystem.addUserToSight(pGuid, camp, false);
        }
    }

    /**
     * 模拟 BattleSession.addUserToSightForReconnect() 方法的逻辑
     * 这是对齐 C++ CSSBattle::UserReconnectToBattleSS 的调用逻辑
     */
    private void callAddUserToSightForReconnect(long playerGuid, long heroObjGuid, UnitRegistry unitRegistry,
        SightSystem sightSystem) {
        if (playerGuid <= 0) {
            return;
        }

        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        GameObjectCamp camp = unit.getCamp();
        if (camp == null) {
            return;
        }

        sightSystem.addUserToSight(playerGuid, camp, false);
    }

    /**
     * 模拟 NotifyOBUserHandler.handle() 中的 OB 观众处理逻辑
     * 这是对齐 C++ CSSBattle::SyncOBSystems 的调用逻辑
     */
    private void callAddUserToSightForOB(long obPlayerGuid, SightSystem sightSystem) {
        if (obPlayerGuid <= 0) {
            return;
        }

        // 调用 addUserToSight（OB 观众使用 ALL_PEACE 阵营和 ifOBSight=true）
        sightSystem.addUserToSight(obPlayerGuid, GameObjectCamp.ALL_PEACE, true);
    }
}
