package com.gzc.just.play.last.war.sceneserver.battle.move;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultWriteDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointWriteDao;

@ExtendWith(MockitoExtension.class)
@DisplayName("NavigationService MoveTar 导航")
class NavigationServiceTest {

    @Mock
    private BattleCapabilityBundle capabilityBundle;

    @Mock
    private GameUnit unit;

    @Mock
    private BattleCapabilityBundle movementAccess;

    @Mock
    private GameUnit obstacle;

    private BattlePathCacheService battlePathCacheService;

    private NavigationService navigationService;

    @BeforeEach
    void setUp() {
        lenient().when(unit.getBattleSession()).thenReturn(movementAccess);
        battlePathCacheService = new BattlePathCacheService();
        navigationService = new NavigationService(battlePathCacheService,
            new AStarPathFinder(new ProcessAStarPathResultWriteDao()),
            capabilityBundle, new BattleUnitImpactService(), QuerySupport.dao(), QuerySupport.access(),
            new ProcessAStarPathResultQueryDao(), new ProcessWorldPointWriteDao());
    }

    @Test
    @DisplayName("无动态阻挡时应缓存路径并复用 waypoint 移动")
    void shouldCachePathWhenNoDynamicObstacle() {
        GridNavMap map = createEmptyMap(12, 12);
        when(capabilityBundle.getNavMap()).thenReturn(map);
        when(unit.getPosX()).thenReturn(1.5);
        when(unit.getPosZ()).thenReturn(1.5);
        when(unit.getImpactTypeOverride()).thenReturn(ImpactType.NO_IMPACT);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WorldPoint>> pathCaptor =
            (ArgumentCaptor<List<WorldPoint>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(List.class);

        navigationService.moveToPosition(1001L, unit, 8.5, 1.5, 6.0);
        navigationService.moveToPosition(1001L, unit, 8.5, 1.5, 6.0);

        verify(movementAccess, times(2)).moveToPositionWithPath(eq(unit), pathCaptor.capture(),
            eq(8.5), eq(1.5), eq(6.0));
        verify(movementAccess, never()).moveToPosition(eq(unit), eq(8.5), eq(1.5), eq(6.0));
        assertEquals(1, pathCaptor.getAllValues().get(0).size(), "直线路径应只保留一个终点 waypoint");
        assertEquals(1, battlePathCacheService.entryCount(map), "无动态阻挡时应写入一条缓存");
    }

    @Test
    @DisplayName("存在动态阻挡时应绕行且不写路径缓存")
    void shouldBypassCacheWhenDynamicObstacleExists() {
        GridNavMap map = createEmptyMap(12, 12);
        when(capabilityBundle.getNavMap()).thenReturn(map);
        when(capabilityBundle.getAllUnits()).thenReturn(List.of(unit, obstacle));
        when(unit.getPosX()).thenReturn(1.5);
        when(unit.getPosZ()).thenReturn(1.5);
        when(unit.getImpactTypeOverride()).thenReturn(ImpactType.ALL);

        when(unit.getCollisionRadiusOverride()).thenReturn(0.4);

        when(obstacle.isDead()).thenReturn(false);
        when(obstacle.isDestroyed()).thenReturn(false);
        when(obstacle.isActive()).thenReturn(true);
        when(obstacle.getPosX()).thenReturn(4.5);
        when(obstacle.getPosZ()).thenReturn(1.5);
        when(obstacle.getCollisionRadiusOverride()).thenReturn(0.4);

        navigationService.moveToPosition(1002L, unit, 8.5, 1.5, 6.0);

        verify(movementAccess).moveToPositionWithPath(eq(unit), anyList(), eq(8.5), eq(1.5), eq(6.0));
        assertEquals(0, battlePathCacheService.entryCount(map), "动态阻挡参与寻路时不应落缓存");
    }

    @Test
    @DisplayName("无可达路径时应标记失败并回退直线移动")
    void shouldFallbackToDirectMoveWhenPathNotFound() {
        GridNavMap map = createWallMap(12, 12, 5);
        when(capabilityBundle.getNavMap()).thenReturn(map);
        when(unit.getPosX()).thenReturn(1.5);
        when(unit.getPosZ()).thenReturn(1.5);
        when(unit.getImpactTypeOverride()).thenReturn(ImpactType.NO_IMPACT);

        navigationService.moveToPosition(1003L, unit, 9.5, 1.5, 6.0);

        verify(movementAccess).markPathFindFailed(eq(unit), anyLong());
        verify(movementAccess).moveToPosition(eq(unit), eq(9.5), eq(1.5), eq(6.0));
        verify(movementAccess, never()).moveToPositionWithPath(eq(unit), anyList(), anyDouble(),
            anyDouble(), anyDouble());
        assertEquals(0, battlePathCacheService.entryCount(map), "失败路径不应写入缓存");
    }

    private static GridNavMap createEmptyMap(int width, int height) {
        return new GridNavMap(0.0, 0.0, 1.0, width, height,
            new ArrayList<>(Collections.nCopies(width * height, Boolean.FALSE)), null);
    }

    private static GridNavMap createWallMap(int width, int height, int wallX) {
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(width * height, Boolean.FALSE));
        for (int y = 0; y < height; y++) {
            blocked.set(wallX + y * width, Boolean.TRUE);
        }
        return new GridNavMap(0.0, 0.0, 1.0, width, height, blocked, null);
    }
}
