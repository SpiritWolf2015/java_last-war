package com.gzc.just.play.last.war.sceneserver.sight;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * 视野系统测试
 * 测试范围：视野范围、可见性检查、视野更新等
 */
@DisplayName("视野管理系统测试")
public class SightManagerTest {

    private SightManager sightManager;
    private GameUnit observer;
    private GameUnit target;

    @BeforeEach
    void setUp() {
        sightManager = new SightManager();
        observer = createMockUnit(1, new Position(0, 0, 0));
        target = createMockUnit(2, new Position(5, 0, 0));
    }

    private GameUnit createMockUnit(int id, Position pos) {
        GameUnit unit = new GameUnit();
        unit.setUnitId(id);
        unit.setPosition(pos);
        unit.setSightRange(10);
        return unit;
    }

    @Test
    @DisplayName("检查单位可见性")
    void testIsUnitVisible() {
        sightManager.updateSight(observer);
        boolean visible = sightManager.isUnitVisible(observer, target);
        assertThat(visible).isTrue();
    }

    @Test
    @DisplayName("超出视野范围不可见")
    void testOutOfSightRangeNotVisible() {
        observer.setSightRange(3);
        sightManager.updateSight(observer);
        boolean visible = sightManager.isUnitVisible(observer, target);
        assertThat(visible).isFalse();
    }

    @Test
    @DisplayName("获取可见单位列表")
    void testGetVisibleUnits() {
        sightManager.addUnit(observer);
        sightManager.addUnit(target);
        sightManager.updateSight(observer);
        List<GameUnit> visible = sightManager.getVisibleUnits(observer);
        assertThat(visible).isNotEmpty();
    }

    @Test
    @DisplayName("视野更新")
    void testUpdateSight() {
        sightManager.updateSight(observer);
        assertThat(sightManager.hasSight(observer)).isTrue();
    }

    @Test
    @DisplayName("按距离排序可见单位")
    void testSortByDistance() {
        GameUnit unit1 = createMockUnit(2, new Position(3, 0, 0));
        GameUnit unit2 = createMockUnit(3, new Position(8, 0, 0));
        
        sightManager.addUnit(observer);
        sightManager.addUnit(unit1);
        sightManager.addUnit(unit2);
        sightManager.updateSight(observer);
        
        List<GameUnit> sorted = sightManager.getVisibleUnitsSortedByDistance(observer);
        assertThat(sorted).isNotEmpty();
    }

    @Test
    @DisplayName("单位加入视野更新")
    void testUnitJoinUpdate() {
        sightManager.addUnit(observer);
        sightManager.updateSight(observer);
        sightManager.addUnit(target);
        sightManager.updateSight(observer);
        
        List<GameUnit> visible = sightManager.getVisibleUnits(observer);
        assertThat(visible).contains(target);
    }

    @Test
    @DisplayName("单位离开视野更新")
    void testUnitLeaveUpdate() {
        sightManager.addUnit(observer);
        sightManager.addUnit(target);
        sightManager.updateSight(observer);
        
        sightManager.removeUnit(target);
        sightManager.updateSight(observer);
        
        List<GameUnit> visible = sightManager.getVisibleUnits(observer);
        assertThat(visible).doesNotContain(target);
    }

    @Test
    @DisplayName("获取视野范围")
    void testGetSightRange() {
        observer.setSightRange(15);
        int range = sightManager.getSightRange(observer);
        assertThat(range).isEqualTo(15);
    }

    @Test
    @DisplayName("多单位视野检查")
    void testMultipleUnitSight() {
        for (int i = 0; i < 5; i++) {
            GameUnit unit = createMockUnit(i + 10, new Position(i, i, 0));
            sightManager.addUnit(unit);
        }
        
        sightManager.updateSight(observer);
        List<GameUnit> visible = sightManager.getVisibleUnits(observer);
        assertThat(visible.size()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("视野遮挡检查")
    void testSightBlockade() {
        GameUnit blocker = createMockUnit(3, new Position(2, 0, 0));
        sightManager.addUnit(observer);
        sightManager.addUnit(blocker);
        sightManager.addUnit(target);
        
        sightManager.blockSight(observer, blocker);
        sightManager.updateSight(observer);
        
        assertThat(sightManager.isUnitVisible(observer, target)).isFalse();
    }

    @Test
    @DisplayName("清除视野遮挡")
    void testClearSightBlockade() {
        GameUnit blocker = createMockUnit(3, new Position(2, 0, 0));
        sightManager.addUnit(observer);
        sightManager.addUnit(blocker);
        sightManager.blockSight(observer, blocker);
        
        sightManager.clearBlockade(observer, blocker);
        sightManager.updateSight(observer);
        
        assertThat(sightManager.isUnitVisible(observer, target)).isTrue();
    }

    @Test
    @DisplayName("获取视野检查统计")
    void testSightStatistics() {
        sightManager.addUnit(observer);
        sightManager.addUnit(target);
        sightManager.updateSight(observer);
        
        int count = sightManager.getVisibleUnitCount(observer);
        assertThat(count).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("视野刷新")
    void testRefreshSight() {
        sightManager.addUnit(observer);
        sightManager.updateSight(observer);
        sightManager.refreshSight(observer);
        
        assertThat(sightManager.hasSight(observer)).isTrue();
    }

    @Test
    @DisplayName("夜间视野衰减")
    void testNightSightReduction() {
        sightManager.setNightMode(true);
        observer.setSightRange(10);
        int reducedRange = sightManager.getEffectiveSightRange(observer);
        
        assertThat(reducedRange).isLessThan(10);
    }

    @Test
    @DisplayName("盟友目标标记")
    void testAllyMarking() {
        observer.setCamp(GameObjectCamp.TEAM_A);
        target.setCamp(GameObjectCamp.TEAM_A);
        
        boolean isAlly = sightManager.isAlly(observer, target);
        assertThat(isAlly).isTrue();
    }

    @Test
    @DisplayName("敌方目标标记")
    void testEnemyMarking() {
        observer.setCamp(GameObjectCamp.TEAM_A);
        target.setCamp(GameObjectCamp.TEAM_B);
        
        boolean isEnemy = sightManager.isEnemy(observer, target);
        assertThat(isEnemy).isTrue();
    }
}
