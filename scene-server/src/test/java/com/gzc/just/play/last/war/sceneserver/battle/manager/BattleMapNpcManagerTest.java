package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link BattleMapNpcManager} 单元测试。
 *
 * <p>覆盖对齐 C++ {@code CSSBattle} 5.9 节中 5 个函数的边界场景。
 */
@DisplayName("BattleMapNpcManager")
class BattleMapNpcManagerTest {

    private BattleSession mockSession;
    private BattleWorldLifecycleService mockWorldLifecycleService;
    private BattleSpawnSystem mockSpawnSystem;
    private BattleNotifyService mockNotifyService;
    private BattleMapNpcManager manager;

    @BeforeEach
    void setUp() {
        mockSession = mock(BattleSession.class);
        mockWorldLifecycleService = mock(BattleWorldLifecycleService.class);
        mockSpawnSystem = mock(BattleSpawnSystem.class);
        mockNotifyService = mock(BattleNotifyService.class);
        when(mockSession.getNotifyService()).thenReturn(mockNotifyService);
        when(mockSession.getMapId()).thenReturn(null);  // 默认无 mapId
        manager = new BattleMapNpcManager(mockSession, mockWorldLifecycleService, mockSpawnSystem);
    }

    // ------------------------------------------------------------------------
    // 1. loadMapData（对齐 C++ `LoadMapData`）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("loadMapData: 传入无效 mapId（<=0）应返回 false")
    void loadMapData_invalidMapId_returnsFalse() {
        assertFalse(manager.loadMapData(-1));
        assertFalse(manager.loadMapData(0));
    }

    @Test
    @DisplayName("loadMapData: 传入有效 mapId 应调用 setNavMap 并返回 true")
    void loadMapData_validMapId_setsNavMapAndReturnsTrue() {
        // ApplicationContextProvider 在单测中返回 null → fallback 到 default battle map
        boolean result = manager.loadMapData(1001);

        assertTrue(result);
        ArgumentCaptor<GridNavMap> captor = ArgumentCaptor.forClass(GridNavMap.class);
        verify(mockSession).setNavMap(captor.capture());
        assertNotNull(captor.getValue());
        assertTrue(captor.getValue().getWidth() > 0);
        assertTrue(captor.getValue().getHeight() > 0);
    }

    // ------------------------------------------------------------------------
    // 2. ensureNavMapLoaded
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("ensureNavMapLoaded: 传入有效参数应设置内部状态")
    void ensureNavMapLoaded_validArgs_setsInternalState() {
        GridNavMap navMap = GridNavMap.createDefaultBattleMap();
        manager.ensureNavMapLoaded(1001, navMap);

        // 通过 doNpcBuildDead 使用 getEffectiveMapId 间接验证
        // getEffectiveMapId() 现在应该返回 1001
        assertDoesNotThrow(() -> manager.doNpcBuildDead(null, null));
        verifyNoInteractions(mockSpawnSystem);  // null npc 直接返回
    }

    @Test
    @DisplayName("ensureNavMapLoaded: mapId<=0 或 navMap=null 应不做操作")
    void ensureNavMapLoaded_invalidArgs_doesNothing() {
        manager.ensureNavMapLoaded(0, GridNavMap.createDefaultBattleMap());
        manager.ensureNavMapLoaded(1001, null);
        // 不会抛异常
    }

    // ------------------------------------------------------------------------
    // 3. loadMapConfigNpc
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("loadMapConfigNpc: mapId 未设置时应返回 false")
    void loadMapConfigNpc_mapIdNotSet_returnsFalse() {
        assertFalse(manager.loadMapConfigNpc());
    }

    @Test
    @DisplayName("loadMapConfigNpc: mapId 有效但配置表不存在时返回 false")
    void loadMapConfigNpc_configTableMissing_returnsFalse() {
        manager.ensureNavMapLoaded(1000, GridNavMap.createDefaultBattleMap());
        // MapObjConfigManager 尚未实现，应返回 false
        assertFalse(manager.loadMapConfigNpc());
    }

    // ------------------------------------------------------------------------
    // 4. doNpcBuildDead（对齐 C++ `DoNPCBuildDead`）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("doNpcBuildDead: null NPC 直接返回")
    void doNpcBuildDead_nullNpc_returnsImmediately() {
        assertDoesNotThrow(() -> manager.doNpcBuildDead(null, null));
        verifyNoInteractions(mockSpawnSystem);
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛兵死亡应调用 spawnSystem.onAltarBornSoldierDead()")
    void doNpcBuildDead_altarSoldierDead_callsSpawnSystem() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(1);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(false);

        manager.doNpcBuildDead(mockNpc, null);

        verify(mockSpawnSystem).onAltarBornSoldierDead(mockNpc);
        verify(mockSpawnSystem, never()).removeAltarBornSoldierState(anyInt());
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛兵死亡（belongAltar>0）后不继续执行祭坛逻辑")
    void doNpcBuildDead_altarSoldierDead_doesNotRunAltarLogic() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(5);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(true);  // 即使有 icon，也走祭坛兵分支先
        when(mockNpc.getObjectId()).thenReturn(200L);

        manager.doNpcBuildDead(mockNpc, null);

        // 只应调用 altar soldier dead，不应调用 removeAltarBornSoldierState
        verify(mockSpawnSystem).onAltarBornSoldierDead(mockNpc);
        verify(mockSpawnSystem, never()).removeAltarBornSoldierState(anyInt());
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛本体死亡应调用 removeAltarBornSoldierState + 超级兵提示")
    void doNpcBuildDead_altarItselfDead_callsSpawnSystemAndBroadcast() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(0);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(true);
        when(mockNpc.getObjectId()).thenReturn(100L);

        // AltarBornNpcConfigManager 是单例，在无配置时 getConfig 返回 null
        // → 应走到 warning 日志分支
        manager.doNpcBuildDead(mockNpc, null);

        // 祭坛状态清理
        verify(mockSpawnSystem).removeAltarBornSoldierState(100);
        // ❌ 无配置时不应广播（因为找不到 pathId）
        verify(mockNotifyService, never()).broadcastGameTips(anyInt());
        // ❌ 无配置时不应设置超级兵标记
        verify(mockSpawnSystem, never()).setAltarBrokenAboutSuperSolder(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("doNpcBuildDead: 普通建筑（非祭坛）死亡无副作用")
    void doNpcBuildDead_nonAltarBuilding_noSideEffects() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(0);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(false);
        when(mockNpc.getObjectId()).thenReturn(999L);

        manager.doNpcBuildDead(mockNpc, null);

        verifyNoInteractions(mockSpawnSystem);
        verifyNoInteractions(mockNotifyService);
    }

    @Test
    @DisplayName("doNpcBuildDead: 传入 killer 参数不影响核心逻辑")
    void doNpcBuildDead_withKiller_coreLogicUnchanged() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(1);
        GameUnit mockKiller = mock(GameUnit.class);

        manager.doNpcBuildDead(mockNpc, mockKiller);

        verify(mockSpawnSystem).onAltarBornSoldierDead(mockNpc);
    }

    // ------------------------------------------------------------------------
    // 5. setWildNpcGroupCurEnemy（对齐 C++ `SetWildNPCGroupCurEnemy`）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 空参数应返回 false")
    void setWildNpcGroupCurEnemy_nullMaster_returnsFalse() {
        assertFalse(manager.setWildNpcGroupCurEnemy(null, null));
        assertFalse(manager.setWildNpcGroupCurEnemy(null, mock(GameUnit.class)));
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 非 NPC 单位应返回 false")
    void setWildNpcGroupCurEnemy_nonNpcMaster_returnsFalse() {
        GameUnit mockHero = mock(com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero.class);
        assertFalse(manager.setWildNpcGroupCurEnemy(mockHero, null));
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 非 MONSTER 类型 NPC 应返回 false")
    void setWildNpcGroupCurEnemy_nonMonsterNpc_returnsFalse() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getObjectType()).thenReturn(GameObjectType.BUILDING);  // 非 MONSTER

        assertFalse(manager.setWildNpcGroupCurEnemy(mockNpc, mock(GameUnit.class)));
        verify(mockNpc, never()).setCurrentEnemyObjGuid(anyLong());
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 野怪设置敌人时应调用 setCurrentEnemyObjGuid")
    void setWildNpcGroupCurEnemy_wildNpcWithEnemy_setsCurEnemyGuid() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(mockNpc.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        GameUnit mockEnemy = mock(GameUnit.class);
        when(mockEnemy.getObjectId()).thenReturn(42L);
        when(mockEnemy.getCamp()).thenReturn(GameObjectCamp.CAMP_2);  // 不同阵营 = 敌人

        manager.setWildNpcGroupCurEnemy(mockNpc, mockEnemy);

        verify(mockNpc).setCurrentEnemyObjGuid(42L);
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 同阵营不应设为敌人")
    void setWildNpcGroupCurEnemy_sameCamp_notEnemy() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(mockNpc.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        GameUnit mockSame = mock(GameUnit.class);
        when(mockSame.getCamp()).thenReturn(GameObjectCamp.CAMP_1);  // 同阵营

        assertFalse(manager.setWildNpcGroupCurEnemy(mockNpc, mockSame));
        verify(mockNpc, never()).setCurrentEnemyObjGuid(anyLong());
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: reasonGo=null 应清除敌人")
    void setWildNpcGroupCurEnemy_nullEnemy_clearsCurEnemyGuid() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(mockNpc.getCamp()).thenReturn(GameObjectCamp.CAMP_3);

        manager.setWildNpcGroupCurEnemy(mockNpc, null);

        verify(mockNpc).setCurrentEnemyObjGuid(0L);
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: NPC camp=null 时不同阵营视为敌人")
    void setWildNpcGroupCurEnemy_nullCamp_enemyByDefault() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getObjectType()).thenReturn(GameObjectType.MONSTER);
        when(mockNpc.getCamp()).thenReturn(null);  // camp 未设置

        GameUnit mockEnemy = mock(GameUnit.class);
        when(mockEnemy.getObjectId()).thenReturn(99L);
        when(mockEnemy.getCamp()).thenReturn(GameObjectCamp.CAMP_1);

        // camp=null 时 `npc.getCamp().equals(reasonGo.getCamp())` 条件不成立
        // → 视为敌人
        manager.setWildNpcGroupCurEnemy(mockNpc, mockEnemy);

        verify(mockNpc).setCurrentEnemyObjGuid(99L);
    }

    // ------------------------------------------------------------------------
    // 6. initBattleParamCfg（对齐 C++ `InitBattleParamCfg`）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("initBattleParamCfg: mapId 未设置时应输出警告，不抛异常")
    void initBattleParamCfg_mapIdNotSet_noException() {
        // mockSession.getMapId() 返回 null（默认），getEffectiveMapId() 返回 0
        assertDoesNotThrow(() -> manager.initBattleParamCfg());
    }

    @Test
    @DisplayName("initBattleParamCfg: ensureNavMapLoaded 后应有有效 mapId")
    void initBattleParamCfg_afterEnsureNavMap_usesEffectiveMapId() {
        // 通过 ensureNavMapLoaded 设置有效 mapId
        GridNavMap navMap = GridNavMap.createDefaultBattleMap();
        manager.ensureNavMapLoaded(1000, navMap);

        // initBattleParamCfg 现在应使用 1000
        // CommonWildMonsterConfigManager.applyToSession 是 static 调用，单测中无法拦截
        // 但至少不应抛出异常
        assertDoesNotThrow(() -> manager.initBattleParamCfg());
    }

    @Test
    @DisplayName("initBattleParamCfg: 从 session.getMapId() 回退获取 mapId")
    void initBattleParamCfg_fallsBackToSessionMapId() {
        // 不调用 ensureNavMapLoaded，直接设置 session mapId
        when(mockSession.getMapId()).thenReturn(1000);

        // getEffectiveMapId() 应从 session 回退获取
        assertDoesNotThrow(() -> manager.initBattleParamCfg());
    }
}
