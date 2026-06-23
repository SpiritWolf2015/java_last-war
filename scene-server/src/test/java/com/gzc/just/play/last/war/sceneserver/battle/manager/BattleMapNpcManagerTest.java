package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link BattleMapNpcManager} 单元测试。
 *
 * <p>覆盖对齐 C++ `CSSBattle` 5.9 节中未实现的 5 个函数：
 * <ul>
 *   <li>{@link BattleMapNpcManager#loadMapData(int)}</li>
 *   <li>{@link BattleMapNpcManager#loadMapConfigNpc()}</li>
 *   <li>{@link BattleMapNpcManager#doNpcBuildDead(NPC, com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit)}</li>
 *   <li>{@link BattleMapNpcManager#setWildNpcGroupCurEnemy(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit, com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit)}</li>
 *   <li>{@link BattleMapNpcManager#initBattleParamCfg()}</li>
 * </ul>
 */
class BattleMapNpcManagerTest {

    private BattleSession mockSession;
    private BattleWorldLifecycleService mockWorldLifecycleService;
    private BattleSpawnSystem mockSpawnSystem;
    private BattleMapNpcManager manager;

    @BeforeEach
    void setUp() {
        mockSession = mock(BattleSession.class);
        mockWorldLifecycleService = mock(BattleWorldLifecycleService.class);
        mockSpawnSystem = mock(BattleSpawnSystem.class);
        manager = new BattleMapNpcManager(mockSession, mockWorldLifecycleService, mockSpawnSystem);
    }

    @Test
    @DisplayName("loadMapData: 传入无效 mapId 应返回 false")
    void loadMapData_invalidMapId_returnsFalse() {
        boolean result = manager.loadMapData(-1);
        assertFalse(result);
    }

    @Test
    @DisplayName("loadMapData: 传入有效 mapId 应返回 true（当前为骨架实现）")
    void loadMapData_validMapId_returnsTrue() {
        boolean result = manager.loadMapData(1001);
        assertTrue(result);
    }

    @Test
    @DisplayName("loadMapConfigNpc: mapId 未设置时应返回 false")
    void loadMapConfigNpc_mapIdNotSet_returnsFalse() {
        boolean result = manager.loadMapConfigNpc();
        assertFalse(result);
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛兵死亡时应调用 spawnSystem.onAltarBornSoldierDead()")
    void doNpcBuildDead_altarSoldierDead_callsSpawnSystem() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(1);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(false);

        manager.doNpcBuildDead(mockNpc, null);

        verify(mockSpawnSystem).onAltarBornSoldierDead(mockNpc);
    }

    @Test
    @DisplayName("doNpcBuildDead: 祭坛本身死亡时应调用 spawnSystem.removeAltarBornSoldierState()")
    void doNpcBuildDead_altarItselfDead_callsSpawnSystem() {
        NPC mockNpc = mock(NPC.class);
        when(mockNpc.getBelongAltar()).thenReturn(0);
        when(mockNpc.isAltarBuildingForIcon()).thenReturn(true);
        when(mockNpc.getObjectId()).thenReturn(100L);

        manager.doNpcBuildDead(mockNpc, null);

        verify(mockSpawnSystem).removeAltarBornSoldierState(100);
    }

    @Test
    @DisplayName("setWildNpcGroupCurEnemy: 传入非 NPC 单位时应直接返回")
    void setWildNpcGroupCurEnemy_nonNpcMaster_returnsImmediately() {
        com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero mockHero = mock(com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero.class);

        // 不应抛出异常
        assertDoesNotThrow(() -> manager.setWildNpcGroupCurEnemy(mockHero, null));
    }

    @Test
    @DisplayName("initBattleParamCfg: mapId 未设置时应输出警告日志（当前为骨架实现）")
    void initBattleParamCfg_mapIdNotSet_logsWarning() {
        // 当前实现会输出 warn 日志，不会抛出异常
        assertDoesNotThrow(() -> manager.initBattleParamCfg());
    }
}
