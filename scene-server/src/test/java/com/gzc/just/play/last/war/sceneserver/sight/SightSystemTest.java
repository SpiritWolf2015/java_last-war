package com.gzc.just.play.last.war.sceneserver.sight;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.process.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;

/**
 * 测试 SightSystem 的 getSightByCamp 方法（对齐 C++ CSSBattle::GetSightByCamp）。
 */
public class SightSystemTest {

    private SightSystem sightSystem;

    @BeforeEach
    void setUp() {
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        sightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());
    }

    @Test
    @DisplayName("4.2: 当阵营视野存在时，返回该阵营视野")
    void testGetSightByCamp_ExistingCamp_ReturnsExistingSight() {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);
        assertEquals(GameObjectCamp.CAMP_1, sight.getCamp());
        assertTrue(sight.isCampSight());

        // 再次获取同一阵营，应该返回同一个实例
        CssSight sameSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertSame(sight, sameSight);
    }

    @Test
    @DisplayName("4.3: 当阵营视野不存在且 ifAutoBuild=true 时，自动创建新阵营视野")
    void testGetSightByCamp_NotExistingCampAutoBuild_ReturnsNewSight() {
        // CAMP_2 尚未创建
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, true, false);
        assertNotNull(sight);
        assertEquals(GameObjectCamp.CAMP_2, sight.getCamp());
        assertTrue(sight.isCampSight());
        assertEquals(SightType.DEFAULT, sight.getSightType());  // 默认不是 OB
    }

    @Test
    @DisplayName("4.4: 当阵营视野不存在且 ifAutoBuild=false 时，返回 null")
    void testGetSightByCamp_NotExistingCampNoAutoBuild_ReturnsNull() {
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_3, false, false);
        assertNull(sight);
    }

    @Test
    @DisplayName("4.5: 当 ifOBSight=true 时，设置返回的 CssSight 类型为 SightType.OB")
    void testGetSightByCamp_IfOBSight_SetsOBType() {
        // 已存在的视野
        CssSight sight1 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, true);
        assertNotNull(sight1);
        assertEquals(SightType.OB, sight1.getSightType());

        // 新创建的视野
        CssSight sight2 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_4, true, true);
        assertNotNull(sight2);
        assertEquals(SightType.OB, sight2.getSightType());
    }

    @Test
    @DisplayName("4.6: 当阵营为 ALL_ENEMY 时，不自动创建阵营视野")
    void testGetSightByCamp_AllEnemy_NoAutoBuild() {
        // ALL_ENEMY 时，即使 ifAutoBuild=true，也返回 null
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.ALL_ENEMY, true, false);
        assertNull(sight);
    }

    @Test
    @DisplayName("4.2 + 4.5: ifOBSight=true 对已有视野的设置")
    void testGetSightByCamp_ExistingCampIfOBSight_ModifiesType() {
        // 先创建（非 OB）
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_5, true, false);
        assertNotNull(sight);
        assertEquals(SightType.DEFAULT, sight.getSightType());

        // 再次获取，带 ifOBSight=true
        CssSight sameSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_5, false, true);
        assertSame(sight, sameSight);
        assertEquals(SightType.OB, sameSight.getSightType());
    }

    @Test
    @DisplayName("边界：camp 为 null 时返回 null")
    void testGetSightByCamp_NullCamp_ReturnsNull() {
        CssSight sight = sightSystem.getSightByCamp(null, true, false);
        assertNull(sight);
    }

    // ==================== removeSightByCamp 测试 ====================

    @Test
    @DisplayName("2.1: 当阵营视野存在时，移除该阵营视野")
    void testRemoveSightByCamp_WhenSightExists_shouldRemoveSight() {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);

        // 验证视野存在
        CssSight existingSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertSame(sight, existingSight);

        // 移除阵营视野
        sightSystem.removeSightByCamp(GameObjectCamp.CAMP_1);

        // 验证视野已被移除（再次获取时应返回 null，因为 ifAutoBuild=false）
        CssSight removedSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertNull(removedSight);
    }

    @Test
    @DisplayName("2.2: 当阵营视野不存在时，什么都不做（无异常）")
    void testRemoveSightByCamp_WhenSightNotExists_shouldDoNothing() {
        // CAMP_2 尚未创建，调用 removeSightByCamp 应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.removeSightByCamp(GameObjectCamp.CAMP_2));
    }

    @Test
    @DisplayName("2.3: 当阵营为 null 时，什么都不做（无异常）")
    void testRemoveSightByCamp_WhenCampIsNull_shouldDoNothing() {
        // camp 为 null，调用 removeSightByCamp 应该直接返回（无异常）
        assertDoesNotThrow(() -> sightSystem.removeSightByCamp(null));
    }

    // ==================== addUserToSight 测试 ====================

    @Test
    @DisplayName("3.1: 当阵营视野存在时，将玩家添加为观察者")
    void testAddUserToSight_WhenSightExists_shouldAddWatcher() throws Exception {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);

        long playerGuid = 12345L;

        // 调用 addUserToSight
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_1, false);

        // 验证玩家被绑定到正确的阵营视野（通过 watcherSightOverrides）
        java.lang.reflect.Field field = SightSystem.class.getDeclaredField("watcherSightOverrides");
        field.setAccessible(true);
        java.util.Map<Long, CssSight> overrides =
            (java.util.Map<Long, CssSight>) field.get(sightSystem);
        assertEquals(sight, overrides.get(playerGuid));

        // 验证玩家被添加为观察者（通过 CssSight.watchers）
        java.lang.reflect.Field watchersField = CssSight.class.getDeclaredField("watchers");
        watchersField.setAccessible(true);
        java.util.Map<Long, Set<Long>> watchers =
            (java.util.Map<Long, Set<Long>>) watchersField.get(sight);
        assertTrue(watchers.containsKey(playerGuid));
    }

    @Test
    @DisplayName("3.2: 当阵营视野不存在时，自动创建并添加观察者")
    void testAddUserToSight_WhenSightNotExists_shouldCreateSightAndAddWatcher() throws Exception {
        long playerGuid = 12345L;

        // CAMP_2 尚未创建
        CssSight sightBefore = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, false, false);
        assertNull(sightBefore);

        // 调用 addUserToSight（会自动创建）
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_2, false);

        // 验证阵营视野已被创建
        CssSight createdSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, false, false);
        assertNotNull(createdSight);

        // 验证玩家被绑定到该视野
        java.lang.reflect.Field field = SightSystem.class.getDeclaredField("watcherSightOverrides");
        field.setAccessible(true);
        java.util.Map<Long, CssSight> overrides =
            (java.util.Map<Long, CssSight>) field.get(sightSystem);
        assertEquals(createdSight, overrides.get(playerGuid));
    }

    @Test
    @DisplayName("3.3: 当阵营为 null 时，什么都不做（无异常）")
    void testAddUserToSight_WhenCampIsNull_shouldDoNothing() {
        long playerGuid = 12345L;

        // camp 为 null，应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.addUserToSight(playerGuid, null, false));
    }

    @Test
    @DisplayName("3.4: 当 playerGuid 无效时，什么都不做（无异常）")
    void testAddUserToSight_WhenPlayerGuidInvalid_shouldDoNothing() {
        // playerGuid <= 0，应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.addUserToSight(0, GameObjectCamp.CAMP_1, false));
        assertDoesNotThrow(() -> sightSystem.addUserToSight(-1, GameObjectCamp.CAMP_1, false));
    }

    @Test
    @DisplayName("3.5: 当 ifOBSight=true 时，创建的视野类型为 SightType.OB")
    void testAddUserToSight_WhenIfOBSightTrue_setsOBType() {
        long playerGuid = 12345L;

        // 调用 addUserToSight 并设置 ifOBSight=true
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_3, true);

        // 验证阵营视野类型为 OB
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_3, false, false);
        assertNotNull(sight);
        assertEquals(SightType.OB, sight.getSightType());
    }

    // ==================== getObWatchers 测试 ====================

    @Test
    @DisplayName("4.4: getObWatchers 只返回 OB 观众")
    void getObWatchersShouldReturnOnlyObWatchers() {
        // 创建 mock PlayerRegistry
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        PlayerRegistry mockRegistry = mock(PlayerRegistry.class);

        // 设置 PlayerRegistry 返回混合的玩家列表（OB 和非 OB）
        java.util.Map<Long, Long> playerToHeroMap =
            new HashMap<>();
        playerToHeroMap.put(100L, 1000L);  // 非 OB 观众
        playerToHeroMap.put(200L, 2000L);  // OB 观众
        playerToHeroMap.put(300L, 3000L);  // OB 观众
        when(mockRegistry.getPlayerToHeroObjGuidMap()).thenReturn(playerToHeroMap);

        // 设置 session.isPlayerObserver() 返回结果
        when(mockSession.getCapabilityBundle().isPlayerObserver(100L)).thenReturn(false);
        when(mockSession.getCapabilityBundle().isPlayerObserver(200L)).thenReturn(true);
        when(mockSession.getCapabilityBundle().isPlayerObserver(300L)).thenReturn(true);
        when(mockSession.getPlayerRegistry()).thenReturn(mockRegistry);

        // 创建 SightSystem  with mock session
        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        SightSystem testSightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        // 调用 getObWatchers()
        Set<Long> obWatchers = testSightSystem.getObWatchers();

        // 验证只返回 OB 观众
        assertEquals(2, obWatchers.size());
        assertTrue(obWatchers.contains(200L));
        assertTrue(obWatchers.contains(300L));
        assertFalse(obWatchers.contains(100L));
    }

    @Test
    @DisplayName("4.4: getObWatchers 当没有 OB 观众时返回空集合")
    void getObWatchersShouldReturnEmptyWhenNoObWatchers() {
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        PlayerRegistry mockRegistry = mock(PlayerRegistry.class);

        // 设置 PlayerRegistry 返回只有非 OB 观众的列表
        java.util.Map<Long, Long> playerToHeroMap =
            new HashMap<>();
        playerToHeroMap.put(100L, 1000L);  // 非 OB 观众
        when(mockRegistry.getPlayerToHeroObjGuidMap()).thenReturn(playerToHeroMap);

        when(mockSession.getCapabilityBundle().isPlayerObserver(100L)).thenReturn(false);
        when(mockSession.getPlayerRegistry()).thenReturn(mockRegistry);

        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        SightSystem testSightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        Set<Long> obWatchers = testSightSystem.getObWatchers();

        assertTrue(obWatchers.isEmpty());
    }

    // ==================== sendMsgToOB 测试 ====================

    @Test
    @DisplayName("4.1: sendMsgToOB 只发送给 OB 观众")
    void sendMsgToOBShouldSendToObWatchersOnly() {
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        PlayerRegistry mockRegistry = mock(PlayerRegistry.class);
        BattleUnicastOutbound mockOutbound = mock(BattleUnicastOutbound.class);

        // 设置 PlayerRegistry 返回混合的玩家列表
        java.util.Map<Long, Long> playerToHeroMap =
            new HashMap<>();
        playerToHeroMap.put(100L, 1000L);  // 非 OB 观众
        playerToHeroMap.put(200L, 2000L);  // OB 观众
        playerToHeroMap.put(300L, 3000L);  // OB 观众
        when(mockRegistry.getPlayerToHeroObjGuidMap()).thenReturn(playerToHeroMap);

        when(mockSession.getCapabilityBundle().isPlayerObserver(100L)).thenReturn(false);
        when(mockSession.getCapabilityBundle().isPlayerObserver(200L)).thenReturn(true);
        when(mockSession.getCapabilityBundle().isPlayerObserver(300L)).thenReturn(true);
        when(mockSession.getPlayerRegistry()).thenReturn(mockRegistry);
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockOutbound);

        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        SightSystem testSightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        // 创建测试消息
        com.google.protobuf.Message testMsg = GSToGC.BattleFinish.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
            .setBulidguid(12345L)
            .build();

        // 调用 sendMsgToOB()
        testSightSystem.sendMsgToOB(testMsg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

        // 验证只发送给 OB 观众（200 和 300）
        verify(mockOutbound, times(1)).sendToUser(eq(200L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE),
            any(byte[].class));
        verify(mockOutbound, times(1)).sendToUser(eq(300L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE),
            any(byte[].class));
        verify(mockOutbound, never()).sendToUser(eq(100L), anyInt(), any(byte[].class));
    }

    @Test
    @DisplayName("4.2: sendMsgToOB 不发送给非 OB 观众")
    void sendMsgToOBShouldNotSendToNonObWatchers() {
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        PlayerRegistry mockRegistry = mock(PlayerRegistry.class);
        BattleUnicastOutbound mockOutbound = mock(BattleUnicastOutbound.class);

        // 设置 PlayerRegistry 返回只有非 OB 观众的列表
        java.util.Map<Long, Long> playerToHeroMap =
            new HashMap<>();
        playerToHeroMap.put(100L, 1000L);  // 非 OB 观众
        when(mockRegistry.getPlayerToHeroObjGuidMap()).thenReturn(playerToHeroMap);

        when(mockSession.getCapabilityBundle().isPlayerObserver(100L)).thenReturn(false);
        when(mockSession.getPlayerRegistry()).thenReturn(mockRegistry);
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockOutbound);

        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        SightSystem testSightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        com.google.protobuf.Message testMsg = GSToGC.BattleFinish.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
            .setBulidguid(12345L)
            .build();

        testSightSystem.sendMsgToOB(testMsg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

        // 验证没有发送消息（因为没有 OB 观众）
        verify(mockOutbound, never()).sendToUser(anyLong(), anyInt(), any(byte[].class));
    }

    @Test
    @DisplayName("4.3: sendMsgToOB 当没有 OB 观众时不发送消息")
    void sendMsgToOBShouldNotSendWhenNoObWatchers() {
        BattleSession mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        PlayerRegistry mockRegistry = mock(PlayerRegistry.class);
        BattleUnicastOutbound mockOutbound = mock(BattleUnicastOutbound.class);

        // 设置 PlayerRegistry 返回空地图（没有 OB 观众）
        when(mockRegistry.getPlayerToHeroObjGuidMap()).thenReturn(new HashMap<>());
        when(mockSession.getPlayerRegistry()).thenReturn(mockRegistry);
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockOutbound);

        org.mockito.Mockito.lenient().when(mockSession.getUnitRegistry().getUnitsMap())
            .thenReturn(new java.util.HashMap<>());
        SightSystem testSightSystem = new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        com.google.protobuf.Message testMsg = GSToGC.BattleFinish.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
            .setBulidguid(12345L)
            .build();

        testSightSystem.sendMsgToOB(testMsg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

        // 验证没有发送消息
        verify(mockOutbound, never()).sendToUser(anyLong(), anyInt(), any(byte[].class));
    }
}
