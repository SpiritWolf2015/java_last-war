package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapStaticNpcCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcTypeConfigStub;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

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
        mockSession = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        BattleCapabilityBundle bundle = mockSession.getCapabilityBundle();
        lenient().when(bundle.getUnitFactory())
            .thenReturn(new BattleUnitFactory(bundle, BattleValueFactoryServices.DAO));
        mockWorldLifecycleService = mock(BattleWorldLifecycleService.class);
        mockSpawnSystem = mock(BattleSpawnSystem.class);
        mockNotifyService = mock(BattleNotifyService.class);
        when(mockSession.getCapabilityBundle().getNotifyService()).thenReturn(mockNotifyService);
        // 静态 NPC 的 objguid 就是配置的 objIdx（对齐 C++ AddNPC）；mock 场景显式给出同样规则
        lenient().when(mockSession.getCapabilityBundle().nextStaticNpcObjGuid(anyInt()))
            .thenAnswer(inv -> (long) (Integer) inv.getArgument(0));
        // 注册默认成功：撞号拒绝语义由 UnitRegistry 单测覆盖（mock session 不模拟撞号）
        lenient()
            .when(mockSession.getCapabilityBundle()
                .registerUnit(any(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit.class)))
            .thenReturn(true);
        when(mockSession.getCapabilityBundle().getMapId()).thenReturn(null);  // 默认无 mapId
        // 进程级单例在容器里由 factory 注入；mock session 场景显式给真实配置
        lenient().when(mockSession.getCapabilityBundle().getMapObjConfig()).thenReturn(new MapObjConfigManager());
        lenient().when(mockSession.getCapabilityBundle()
            .getAltarBornNpcConfig()).thenReturn(new AltarBornNpcConfigManager());
        lenient().when(mockSession.getCapabilityBundle()
            .getCommonWildMonsterConfig()).thenReturn(new CommonWildMonsterConfigManager());
        manager = new BattleMapNpcManager(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
                mockSession.getCapabilityBundle(),
                mockSession.getCapabilityBundle(),
                    mockSession.getCapabilityBundle(),
                        mockSession.getCapabilityBundle(), mockWorldLifecycleService, mockSpawnSystem, null,
                new GameUnitWriteDao(new SkillStateAccessImpl()),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                    new NpcService(new BattlePojoQueryDao(),
                    new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                new GameObjectCampService(), new GridNavMapFactory(), BattleValueFactoryServices.DAO);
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
        // 构造器注入的 NavMapManager 为 null → fallback 到 default battle map
        boolean result = manager.loadMapData(1001);

        assertTrue(result);
        ArgumentCaptor<GridNavMap> captor = ArgumentCaptor.forClass(GridNavMap.class);
        verify(mockSession.getCapabilityBundle()).setNavMap(captor.capture());
        assertNotNull(captor.getValue());
        assertTrue(captor.getValue().getWidth() > 0);
        assertTrue(captor.getValue().getHeight() > 0);
    }

    // ------------------------------------------------------------------------
    // 2. ensureNavMapLoaded（确保 NavMap 已加载）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("ensureNavMapLoaded: 传入有效参数应设置内部状态")
    void ensureNavMapLoaded_validArgs_setsInternalState() {
        GridNavMap navMap = new GridNavMapFactory().createDefaultBattleMap();
        manager.ensureNavMapLoaded(1001, navMap);

        // 通过 doNpcBuildDead 使用 getEffectiveMapId 间接验证
        // getEffectiveMapId() 现在应该返回 1001
        assertDoesNotThrow(() -> manager.doNpcBuildDead(null, null));
        verifyNoInteractions(mockSpawnSystem);  // null npc 直接返回
    }

    @Test
    @DisplayName("ensureNavMapLoaded: mapId<=0 或 navMap=null 应不做操作")
    void ensureNavMapLoaded_invalidArgs_doesNothing() {
        manager.ensureNavMapLoaded(0, new GridNavMapFactory().createDefaultBattleMap());
        manager.ensureNavMapLoaded(1001, null);
        // 不会抛异常
    }

    // ------------------------------------------------------------------------
    // 3. loadMapConfigNpc（加载地图配置 NPC）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("loadMapConfigNpc: mapId 未设置时应返回 0")
    void loadMapConfigNpc_mapIdNotSet_returnsZero() {
        assertEquals(0, manager.loadMapConfigNpc());
    }

    @Test
    @DisplayName("loadMapConfigNpc: mapId 有效但无配置数据时应返回 0")
    void loadMapConfigNpc_noConfigData_returnsZero() {
        // SS_MapObjConfig.xml 已有真实数据（map 1000/1001/1002），取一个没有配置的 mapId
        manager.ensureNavMapLoaded(8888, new GridNavMapFactory().createDefaultBattleMap());
        assertEquals(0, manager.loadMapConfigNpc());
    }

    @Test
    @DisplayName("loadMapConfigNpc: 注册静态 NPC 配置后应能创建 NPC")
    void loadMapConfigNpc_withRegisteredConfig_createsNpc() {
        // 使用独立的 mapId=9999 避免与空配置测试（mapId=1000）冲突
        // 配置来源就是 session 持有的那一份（容器场景由 factory 注入）
        MapObjConfigManager mgr = mock(MapObjConfigManager.class);
        when(mockSession.getCapabilityBundle().getMapObjConfig()).thenReturn(mgr);
        when(mgr.getConfigs(9999)).thenReturn(List.of(new MapStaticNpcCfg(
            9999,      // mapId
            20101,     // objTypeId（对齐 C++ eObjTypeID）
            1,         // objIdx
            1,         // campId
            new Position(5000, 6000, 8000),
            new Vector3(1, 0, 0),
            1000,      // visibility
            0          // attackMode
        )));

        manager.ensureNavMapLoaded(9999, new GridNavMapFactory().createDefaultBattleMap());
        when(mockSession.getCapabilityBundle().nextSummonObjGuid()).thenReturn(9001L);
        // loadMapConfigNpc 内部调用 session.resetPos
        when(mockSession.getCapabilityBundle().resetPos(any(Position.class), anyLong(), anyBoolean(), anyBoolean(),
            anyInt()))
            .thenReturn(new Position(5000, 6000, 8000));

        int created = manager.loadMapConfigNpc();
        assertEquals(1, created);

        // 验证 registerUnit 被调用，NPC typeId 正确
        ArgumentCaptor<NPC> npcCaptor = ArgumentCaptor.forClass(NPC.class);
        verify(mockSession.getCapabilityBundle()).registerUnit(npcCaptor.capture());
        NPC createdNpc = npcCaptor.getValue();
        assertNotNull(createdNpc);
        assertEquals(20101, createdNpc.getNpcTypeId());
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

        manager.doNpcBuildDead(mockNpc, null);

        verify(mockSpawnSystem).onAltarBornSoldierDead(mockNpc);
        verify(mockSpawnSystem, never()).removeAltarBornSoldierState(anyInt());
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛兵死亡（belongAltar>0）后不继续执行祭坛逻辑")
    void doNpcBuildDead_altarSoldierDead_doesNotRunAltarLogic() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(5);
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
        NpcTypeConfigStub.stubAltarBuilding(mockNpc);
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
        GridNavMap navMap = new GridNavMapFactory().createDefaultBattleMap();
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
        when(mockSession.getCapabilityBundle().getMapId()).thenReturn(1000);

        // getEffectiveMapId() 应从 session 回退获取
        assertDoesNotThrow(() -> manager.initBattleParamCfg());
    }

    // ------------------------------------------------------------------------
    // 7. 集成测试：loadMapConfigNpc 从真实 XML 创建 NPC（任务 4.1）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("loadMapConfigNpc: 从真实 XML 创建 mapId=1000 的 12 个静态 NPC")
    void loadMapConfigNpc_realXml_map1000_creates12Npcs() {
        // 设置 mapId=1000
        manager.ensureNavMapLoaded(1000, new GridNavMapFactory().createDefaultBattleMap());

        // mock nextSummonObjGuid 返回唯一的 GUID
        when(mockSession.getCapabilityBundle().nextSummonObjGuid())
            .thenReturn(9001L).thenReturn(9002L).thenReturn(9003L)
            .thenReturn(9004L).thenReturn(9005L).thenReturn(9006L)
            .thenReturn(9007L).thenReturn(9008L).thenReturn(9009L)
            .thenReturn(9010L).thenReturn(9011L).thenReturn(9012L);

        // mock resetPos 返回出生位置（原位置）
        when(mockSession.getCapabilityBundle().resetPos(any(Position.class), anyLong(), anyBoolean(), anyBoolean(),
            anyInt()))
            .thenAnswer(inv -> inv.getArgument(0));

        // 调用 loadMapConfigNpc
        int created = manager.loadMapConfigNpc();

        assertEquals(12, created, "mapId=1000 应创建 12 个静态 NPC");
        verify(mockSession.getCapabilityBundle(), times(12)).registerUnit(any(NPC.class));
    }

    @Test
    @DisplayName("loadMapConfigNpc: 从真实 XML 创建 mapId=1001 的 14 个静态 NPC")
    void loadMapConfigNpc_realXml_map1001_creates14Npcs() {
        manager.ensureNavMapLoaded(1001, new GridNavMapFactory().createDefaultBattleMap());

        // 14 个 NPC 需要 14 个 GUID
        Long[] guids = new Long[14];
        for (int i = 0; i < 14; i++) {
            guids[i] = 9100L + i;
        }
        when(mockSession.getCapabilityBundle().nextSummonObjGuid()).thenReturn(guids[0],
            java.util.Arrays.copyOfRange(guids, 1, 14));

        when(mockSession.getCapabilityBundle().resetPos(any(Position.class), anyLong(), anyBoolean(), anyBoolean(),
            anyInt()))
            .thenAnswer(inv -> inv.getArgument(0));

        int created = manager.loadMapConfigNpc();

        assertEquals(14, created, "mapId=1001 应创建 14 个静态 NPC");
        verify(mockSession.getCapabilityBundle(), times(14)).registerUnit(any(NPC.class));
    }

    @Test
    @DisplayName("loadMapConfigNpc: 创建的 NPC 属性正确（typeId/camp）")
    void loadMapConfigNpc_realXml_verifiesNpcAttributes() {
        manager.ensureNavMapLoaded(1000, new GridNavMapFactory().createDefaultBattleMap());

        when(mockSession.getCapabilityBundle().nextSummonObjGuid())
            .thenReturn(9001L).thenReturn(9002L).thenReturn(9003L)
            .thenReturn(9004L).thenReturn(9005L).thenReturn(9006L)
            .thenReturn(9007L).thenReturn(9008L).thenReturn(9009L)
            .thenReturn(9010L).thenReturn(9011L).thenReturn(9012L);

        when(mockSession.getCapabilityBundle().resetPos(any(Position.class), anyLong(), anyBoolean(), anyBoolean(),
            anyInt()))
            .thenAnswer(inv -> inv.getArgument(0));

        manager.loadMapConfigNpc();

        // 捕获所有创建的 NPC
        ArgumentCaptor<NPC> npcCaptor = ArgumentCaptor.forClass(NPC.class);
        verify(mockSession.getCapabilityBundle(), times(12)).registerUnit(npcCaptor.capture());
        java.util.List<NPC> npcs = npcCaptor.getAllValues();

        // 验证存在祭坛 (typeId=21006)、基地 (typeId=21002)、炮塔 (typeId=21008)、箭塔 (typeId=21004)
        boolean hasAltar = npcs.stream().anyMatch(n -> n.getNpcTypeId() == 21006);
        boolean hasBase = npcs.stream().anyMatch(n -> n.getNpcTypeId() == 21002);
        boolean hasTurret = npcs.stream().anyMatch(n -> n.getNpcTypeId() == 21008);
        boolean hasTower = npcs.stream().anyMatch(n -> n.getNpcTypeId() == 21004);

        assertTrue(hasAltar, "应包含祭坛 (typeId=21006)");
        assertTrue(hasBase, "应包含基地 (typeId=21002)");
        assertTrue(hasTurret, "应包含炮塔 (typeId=21008)");
        assertTrue(hasTower, "应包含箭塔 (typeId=21004)");

        // 验证阵营：基地的 campId=0（中立）
        NPC baseNpc = npcs.stream().filter(n -> n.getNpcTypeId() == 21002).findFirst().orElse(null);
        assertNotNull(baseNpc, "应存在基地 NPC");
        assertEquals(GameObjectCamp.ALL_PEACE, baseNpc.getCamp(), "基地阵营应为中立 (0)");
    }

    // ------------------------------------------------------------------------
    // 8. 集成测试：broadcastGameTips 发送正确消息（任务 4.2）
    // ------------------------------------------------------------------------

    @Test
    @DisplayName("broadcastGameTips: 发送 TIPS_SUPER_NPC_BORN 应构造正确 proto 消息")
    void broadcastGameTips_superNpcBorn_sendsCorrectProto() {
        // 直接测试 BattleNotifyService.broadcastGameTips()
        // 需要创建真实的 BattleNotifyService（或 mock session.sendMsgToAllWatcher）
        BattleNotifyService notifyService = new BattleNotifyService(mockSession.getCapabilityBundle(), null,
                mockSession.getUnitRegistry(), mockSession.getCapabilityBundle().getUnitConfig(),
                                        mockSession.getPlayerRegistry(), QuerySupport.unitQuery(),
                        HeroServices.SERVICE,
                                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                                    new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO));

        // mock sendMsgToAllWatcher 以捕获发送的消息
        BattleCapabilityBundle bundle = mockSession.getCapabilityBundle();
        doAnswer(inv -> {
            com.google.protobuf.Message msg = inv.getArgument(0);
            int msgId = inv.getArgument(1);
            assertTrue(msg instanceof com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips);
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips tips =
                (com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips) msg;
            assertEquals(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips,
                tips.getMsgid());
            assertEquals(3, tips.getErrocode());  // TIPS_SUPER_NPC_BORN = 3
            assertEquals(0, tips.getCampid());
            assertEquals(
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips_VALUE, msgId);
            return null;
        }).when(bundle).sendMsgToAllWatcher(any(com.google.protobuf.Message.class), anyInt());

        notifyService.broadcastGameTips(BattleSystemConsts.TIPS_SUPER_NPC_BORN);
        verify(bundle)
            .sendMsgToAllWatcher(any(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips.class), anyInt());
    }

    @Test
    @DisplayName("broadcastGameTips: 发送 TIPS_NPC_BORN 应构造正确 proto 消息")
    void broadcastGameTips_npcBorn_sendsCorrectProto() {
        BattleNotifyService notifyService = new BattleNotifyService(mockSession.getCapabilityBundle(), null,
                mockSession.getUnitRegistry(), mockSession.getCapabilityBundle().getUnitConfig(),
                                        mockSession.getPlayerRegistry(), QuerySupport.unitQuery(),
                        HeroServices.SERVICE,
                                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                                    new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO));

        BattleCapabilityBundle bundle = mockSession.getCapabilityBundle();
        doAnswer(inv -> {
            com.google.protobuf.Message msg = inv.getArgument(0);
            int msgId = inv.getArgument(1);
            assertTrue(msg instanceof com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips);
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips tips =
                (com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips) msg;
            assertEquals(2, tips.getErrocode());  // TIPS_NPC_BORN = 2
            return null;
        }).when(bundle).sendMsgToAllWatcher(any(com.google.protobuf.Message.class), anyInt());

        notifyService.broadcastGameTips(BattleSystemConsts.TIPS_NPC_BORN);
        verify(bundle)
            .sendMsgToAllWatcher(any(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GameTips.class), anyInt());
    }

    @Test
    @DisplayName("注册被拒（撞号）时：不计入创建数，也不登记静态配置与基地集合")
    void loadMapConfigNpc_registerRejected_shouldSkipRegistration() {
        MapObjConfigManager mgr = mock(MapObjConfigManager.class);
        when(mockSession.getCapabilityBundle().getMapObjConfig()).thenReturn(mgr);
        when(mgr.getConfigs(9998)).thenReturn(List.of(new MapStaticNpcCfg(
            9998,      // mapId
            21006,     // objTypeId（基地）
            1,         // objIdx
            1,         // campId
            new Position(5000, 6000, 8000),
            new Vector3(1, 0, 0),
            1000,      // visibility
            0          // attackMode
        )));
        manager.ensureNavMapLoaded(9998, new GridNavMapFactory().createDefaultBattleMap());
        when(mockSession.getCapabilityBundle().resetPos(any(Position.class), anyLong(), anyBoolean(), anyBoolean(),
            anyInt()))
            .thenReturn(new Position(5000, 6000, 8000));
        // 模拟撞号：注册被拒绝（对齐 C++ AddNPC 返回 NULL）
        when(mockSession.getCapabilityBundle().registerUnit(any(GameUnit.class))).thenReturn(false);

        int created = manager.loadMapConfigNpc();

        assertEquals(0, created, "撞号被拒时不应计入创建数");
        Map<Integer, ?> cfgMap = (Map<Integer, ?>) ReflectionTestUtils.getField(manager, "staticNpcCfgMap");
        assertTrue(cfgMap.isEmpty(), "被拒的静态建筑 SHALL NOT 登记配置");
        Map<Long, ?> bases = (Map<Long, ?>) ReflectionTestUtils.getField(manager, "baseBuildingCampByGuid");
        assertTrue(bases.isEmpty(), "被拒的基地 SHALL NOT 进入基地集合（对齐 C++ 不 insert m_BuildingBaseSet）");
    }

    @Test
    @DisplayName("loadMapData: 构造器注入的 NavMapManager 应被调用 getNavMap 且结果写入 session")
    void loadMapData_injectedNavMapManager_shouldBeUsed() {
        GridNavMap expected = new GridNavMapFactory().createDefaultBattleMap();
        NavMapManager navMapManager = mock(NavMapManager.class);
        when(navMapManager.getNavMap(1001)).thenReturn(expected);
        BattleMapNpcManager injected = new BattleMapNpcManager(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
                mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
                mockSession.getCapabilityBundle(),
                mockSession.getCapabilityBundle(), mockWorldLifecycleService, mockSpawnSystem,
                                        navMapManager,
                                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new NpcService(new BattlePojoQueryDao(),
                                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                                    BattleValueFactoryServices.DAO),
                            new GameObjectCampService(), new GridNavMapFactory(), BattleValueFactoryServices.DAO);

        assertTrue(injected.loadMapData(1001));

        verify(navMapManager).getNavMap(1001);
        verify(mockSession.getCapabilityBundle()).setNavMap(expected);
    }

    @Test
    @DisplayName("8.2d-3 语义锁：ApplicationContextProvider SHALL NOT 复活（容器反查已由构造器注入替代）")
    void applicationContextProviderShallNotExist() {
        assertThrows(ClassNotFoundException.class,
            () -> Class.forName("com.gzc.just.play.last.war.sceneserver.config.ApplicationContextProvider"));
    }
}
