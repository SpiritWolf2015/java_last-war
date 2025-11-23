package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Position 位置类测试
 * 测试范围：位置初始化、距离计算、范围检查等
 */
@DisplayName("Position 位置系统测试")
public class PositionTest {

    private Position pos1;
    private Position pos2;

    @BeforeEach
    void setUp() {
        pos1 = new Position(0, 0, 0);
        pos2 = new Position(3, 4, 0);
    }

    @Test
    @DisplayName("创建位置对象")
    void testCreatePosition() {
        assertThat(pos1.getX()).isEqualTo(0);
        assertThat(pos1.getY()).isEqualTo(0);
        assertThat(pos1.getZ()).isEqualTo(0);
    }

    @Test
    @DisplayName("计算两点距离")
    void testDistance() {
        double distance = pos1.distance(pos2);
        assertThat(distance).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("距离平方")
    void testDistanceSquared() {
        double distSq = pos1.distanceSquared(pos2);
        assertThat(distSq).isEqualTo(25.0);
    }

    @Test
    @DisplayName("位置复制")
    void testCopy() {
        Position copy = new Position(pos1.getX(), pos1.getY(), pos1.getZ());
        assertThat(copy).isEqualTo(pos1);
    }

    @Test
    @DisplayName("位置偏移")
    void testOffset() {
        Position offset = new Position(pos1.getX() + 5, pos1.getY() + 5, pos1.getZ());
        double distance = pos1.distance(offset);
        assertThat(distance).isCloseTo(Math.sqrt(50), within(0.01));
    }

    @Test
    @DisplayName("在范围内判断")
    void testIsInRange() {
        boolean inRange = pos1.distance(pos2) <= 6.0;
        assertThat(inRange).isTrue();
    }

    @Test
    @DisplayName("超出范围判断")
    void testOutOfRange() {
        boolean outOfRange = pos1.distance(pos2) > 6.0;
        assertThat(outOfRange).isFalse();
    }

    @Test
    @DisplayName("正负坐标处理")
    void testNegativeCoordinates() {
        Position negative = new Position(-3, -4, 0);
        double distance = pos1.distance(negative);
        assertThat(distance).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("3D 距离计算")
    void test3DDistance() {
        Position pos3d1 = new Position(0, 0, 0);
        Position pos3d2 = new Position(2, 2, 1);
        double distance = pos3d1.distance(pos3d2);
        assertThat(distance).isCloseTo(3.0, within(0.01));
    }

    @Test
    @DisplayName("同一点距离为零")
    void testSamePointDistance() {
        Position same = new Position(pos1.getX(), pos1.getY(), pos1.getZ());
        double distance = pos1.distance(same);
        assertThat(distance).isCloseTo(0.0, within(0.01));
    }

    @Test
    @DisplayName("位置相等性")
    void testPositionEquality() {
        Position pos3 = new Position(3, 4, 0);
        assertThat(pos2).isEqualTo(pos3);
    }

    @Test
    @DisplayName("超大坐标值")
    void testLargeCoordinates() {
        Position large1 = new Position(1000000, 2000000, 3000000);
        Position large2 = new Position(1000003, 2000004, 3000000);
        double distance = large1.distance(large2);
        assertThat(distance).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("浮点数精度")
    void testFloatingPointPrecision() {
        Position fp1 = new Position(0.1 + 0.2, 0, 0);
        Position fp2 = new Position(0.3, 0, 0);
        double distance = fp1.distance(fp2);
        assertThat(distance).isCloseTo(0.0, within(0.05));
    }
}
