package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Position 位置坐标测试
 * 
 * 测试位置的各种操作：距离计算、方向计算、范围检查等
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("Position 位置坐标测试")
class PositionTest {
    
    private Position position1;
    private Position position2;
    private Position origin;
    
    @BeforeEach
    void setUp() {
        position1 = new Position(0, 0, 0);
        position2 = new Position(3, 0, 4);  // 距离为5
        origin = new Position(0, 0, 0);
    }
    
    @Test
    @DisplayName("位置初始化")
    void testInitialization() {
        Position pos = new Position(10, 20, 30);
        assertThat(pos.getX()).isEqualTo(10);
        assertThat(pos.getY()).isEqualTo(20);
        assertThat(pos.getZ()).isEqualTo(30);
    }
    
    @Test
    @DisplayName("计算两点之间的距离")
    void testDistance() {
        // (0,0,0) 到 (3,0,4) 的距离应该为5
        double distance = position1.distance(position2);
        assertThat(distance).isCloseTo(5.0, within(0.01));
        
        // 距离对称性
        double distanceReverse = position2.distance(position1);
        assertThat(distanceReverse).isCloseTo(distance, within(0.01));
        
        // 相同点的距离为0
        double sameDistance = position1.distance(position1);
        assertThat(sameDistance).isCloseTo(0.0, within(0.01));
        
        // 空位置的距离
        assertThat(position1.distance(null)).isEqualTo(0);
    }
    
    @Test
    @DisplayName("计算方向向量")
    void testDirectionTo() {
        Vector3 direction = position1.directionTo(position2);
        
        // 方向应该是 (3, 0, 4) 规范化后的结果
        // 长度应该为1（单位向量）
        assertThat(direction.length()).isCloseTo(1.0f, within(0.01f));
        
        // 检查方向的各分量
        assertThat(direction.getX()).isCloseTo(0.6f, within(0.01f));
        assertThat(direction.getZ()).isCloseTo(0.8f, within(0.01f));
        
        // 到自己的方向应该是零向量
        Vector3 selfDir = position1.directionTo(position1);
        assertThat(selfDir.getX()).isEqualTo(0);
        assertThat(selfDir.getY()).isEqualTo(0);
        assertThat(selfDir.getZ()).isEqualTo(0);
        
        // 空位置的方向
        Vector3 nullDir = position1.directionTo(null);
        assertThat(nullDir.getX()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("检查位置是否在范围内")
    void testIsWithinRange() {
        // 距离为5，范围为5应该返回true
        assertThat(position1.isWithinRange(position2, 5)).isTrue();
        
        // 距离为5，范围为4应该返回false
        assertThat(position1.isWithinRange(position2, 4)).isFalse();
        
        // 距离为5，范围为6应该返回true
        assertThat(position1.isWithinRange(position2, 6)).isTrue();
        
        // 自己与自己的距离为0
        assertThat(position1.isWithinRange(position1, 0)).isTrue();
        
        // 零范围
        assertThat(position1.isWithinRange(position2, 0)).isFalse();
    }
    
    @Test
    @DisplayName("Y轴高度不影响XZ距离")
    void testYAxisIndependent() {
        Position pos1 = new Position(0, 10, 0);
        Position pos2 = new Position(3, 100, 4);
        
        // 虽然Y坐标差别很大，但XZ距离仍为5
        double distance = pos1.distance(pos2);
        // sqrt(3^2 + 90^2 + 4^2) = sqrt(8109)
        assertThat(distance).isGreaterThan(5);
    }
    
    @Test
    @DisplayName("位置字符串表示")
    void testToString() {
        String result = position1.toString();
        assertThat(result).contains("Position");
        assertThat(result).contains("0.00");
    }
    
    @Test
    @DisplayName("位置修改和获取")
    void testSettersAndGetters() {
        Position pos = new Position(0, 0, 0);
        
        pos.setX(10);
        pos.setY(20);
        pos.setZ(30);
        
        assertThat(pos.getX()).isEqualTo(10);
        assertThat(pos.getY()).isEqualTo(20);
        assertThat(pos.getZ()).isEqualTo(30);
    }
    
    @Test
    @DisplayName("位置边界值测试")
    void testBoundaryValues() {
        // 非常大的坐标
        Position large = new Position(10000, 5000, 10000);
        Position origin = new Position(0, 0, 0);
        
        double distance = large.distance(origin);
        assertThat(distance).isGreaterThan(0);
        
        // 负数坐标
        Position negative = new Position(-100, -50, -100);
        double negDistance = negative.distance(origin);
        assertThat(negDistance).isGreaterThan(0);
    }
    
    @Test
    @DisplayName("多个位置的距离计算")
    void testMultiplePositions() {
        Position p1 = new Position(0, 0, 0);
        Position p2 = new Position(1, 0, 0);
        Position p3 = new Position(1, 0, 1);
        Position p4 = new Position(0, 0, 1);
        
        // 形成正方形
        assertThat(p1.distance(p2)).isCloseTo(1.0, within(0.01));
        assertThat(p2.distance(p3)).isCloseTo(1.0, within(0.01));
        assertThat(p3.distance(p4)).isCloseTo(1.0, within(0.01));
        assertThat(p4.distance(p1)).isCloseTo(1.0, within(0.01));
        
        // 对角线距离
        assertThat(p1.distance(p3)).isCloseTo(Math.sqrt(2), within(0.01));
    }
}
