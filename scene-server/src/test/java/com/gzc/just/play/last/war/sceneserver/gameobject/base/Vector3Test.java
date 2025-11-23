package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Vector3 三维向量测试
 * 测试范围：向量长度、规范化、运算、距离计算等
 */
@DisplayName("Vector3 三维向量测试")
public class Vector3Test {

    private Vector3 vector1;
    private Vector3 vector2;

    @BeforeEach
    void setUp() {
        vector1 = new Vector3(3, 4, 0);
        vector2 = new Vector3(1, 1, 1);
    }

    @Test
    @DisplayName("计算向量长度")
    void testLength() {
        double length = vector1.length();
        assertThat(length).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("计算向量平方长度")
    void testLengthSquared() {
        double lengthSquared = vector1.lengthSquared();
        assertThat(lengthSquared).isEqualTo(25.0);
    }

    @Test
    @DisplayName("向量规范化")
    void testNormalize() {
        Vector3 normalized = vector1.normalize();
        assertThat(normalized.length()).isCloseTo(1.0, within(0.01));
    }

    @Test
    @DisplayName("计算向量点积")
    void testDot() {
        double dot = vector1.dot(vector2);
        assertThat(dot).isEqualTo(7.0); // 3*1 + 4*1 + 0*1 = 7
    }

    @Test
    @DisplayName("计算向量叉积")
    void testCross() {
        Vector3 cross = vector1.cross(vector2);
        assertThat(cross.x).isCloseTo(4.0, within(0.01));
        assertThat(cross.y).isCloseTo(-3.0, within(0.01));
        assertThat(cross.z).isCloseTo(-1.0, within(0.01));
    }

    @Test
    @DisplayName("向量加法")
    void testAdd() {
        Vector3 result = vector1.add(vector2);
        assertThat(result.x).isEqualTo(4.0);
        assertThat(result.y).isEqualTo(5.0);
        assertThat(result.z).isEqualTo(1.0);
    }

    @Test
    @DisplayName("向量减法")
    void testSubtract() {
        Vector3 result = vector1.subtract(vector2);
        assertThat(result.x).isEqualTo(2.0);
        assertThat(result.y).isEqualTo(3.0);
        assertThat(result.z).isEqualTo(-1.0);
    }

    @Test
    @DisplayName("向量数乘")
    void testMultiply() {
        Vector3 result = vector1.multiply(2.0f);
        assertThat(result.x).isEqualTo(6.0);
        assertThat(result.y).isEqualTo(8.0);
        assertThat(result.z).isEqualTo(0.0);
    }

    @Test
    @DisplayName("向量距离计算")
    void testDistance() {
        Vector3 v1 = new Vector3(0, 0, 0);
        Vector3 v2 = new Vector3(3, 4, 0);
        double distance = v1.distance(v2);
        assertThat(distance).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("零向量")
    void testZeroVector() {
        Vector3 zero = Vector3.ZERO;
        assertThat(zero.length()).isCloseTo(0.0, within(0.01));
    }

    @Test
    @DisplayName("向量相等性")
    void testEquality() {
        Vector3 v1 = new Vector3(1, 2, 3);
        Vector3 v2 = new Vector3(1, 2, 3);
        assertThat(v1).isEqualTo(v2);
    }

    @Test
    @DisplayName("向量不相等")
    void testInequality() {
        Vector3 v1 = new Vector3(1, 2, 3);
        Vector3 v2 = new Vector3(1, 2, 4);
        assertThat(v1).isNotEqualTo(v2);
    }

    @Test
    @DisplayName("浮点数精度测试")
    void testFloatingPointPrecision() {
        Vector3 v1 = new Vector3(0.1 + 0.2, 0, 0);
        Vector3 v2 = new Vector3(0.3, 0, 0);
        assertThat(v1.x).isCloseTo(v2.x, within(0.01));
    }

    @Test
    @DisplayName("大数值向量")
    void testLargeVector() {
        Vector3 large = new Vector3(1000000, 2000000, 3000000);
        double length = large.length();
        assertThat(length).isGreaterThan(0);
    }

    @Test
    @DisplayName("负数向量")
    void testNegativeVector() {
        Vector3 negative = new Vector3(-3, -4, 0);
        double length = negative.length();
        assertThat(length).isCloseTo(5.0, within(0.01));
    }
}
