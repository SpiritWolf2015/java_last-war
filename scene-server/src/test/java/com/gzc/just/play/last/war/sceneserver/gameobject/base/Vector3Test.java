package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Vector3 单位向量测试
 * 
 * 测试向量的各种操作：长度、规范化、点积、叉积、加减乘除等
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("Vector3 三维向量测试")
class Vector3Test {
    
    private Vector3 vector1;
    private Vector3 vector2;
    private Vector3 zero;
    
    @BeforeEach
    void setUp() {
        vector1 = new Vector3(3, 4, 0);  // 长度为5
        vector2 = new Vector3(1, 0, 1);  // 长度为sqrt(2)
        zero = new Vector3(0, 0, 0);
    }
    
    @Test
    @DisplayName("向量初始化")
    void testInitialization() {
        Vector3 v = new Vector3(1, 2, 3);
        assertThat(v.getX()).isEqualTo(1);
        assertThat(v.getY()).isEqualTo(2);
        assertThat(v.getZ()).isEqualTo(3);
    }
    
    @Test
    @DisplayName("计算向量长度")
    void testLength() {
        assertThat(vector1.length()).isCloseTo(5.0f, within(0.01f));
        assertThat(zero.length()).isCloseTo(0.0f, within(0.01f));
    }
    
    @Test
    @DisplayName("向量规范化")
    void testNormalize() {
        Vector3 normalized = vector1.normalize();
        assertThat(normalized.length()).isCloseTo(1.0f, within(0.01f));
        
        // 零向量规范化应返回零向量
        Vector3 zeroNorm = zero.normalize();
        assertThat(zeroNorm.getX()).isEqualTo(0);
        assertThat(zeroNorm.getY()).isEqualTo(0);
        assertThat(zeroNorm.getZ()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("向量点积")
    void testDotProduct() {
        float dot = vector1.dot(vector2);
        // (3,4,0) · (1,0,1) = 3*1 + 4*0 + 0*1 = 3
        assertThat(dot).isCloseTo(3.0f, within(0.01f));
        
        // 点积交换律
        float dotReverse = vector2.dot(vector1);
        assertThat(dotReverse).isCloseTo(dot, within(0.01f));
        
        // 空向量点积
        assertThat(vector1.dot(null)).isEqualTo(0);
    }
    
    @Test
    @DisplayName("向量叉积")
    void testCrossProduct() {
        Vector3 cross = vector1.cross(vector2);
        // (3,4,0) × (1,0,1) = (4*1-0*0, 0*1-3*1, 3*0-4*1) = (4, -3, -4)
        assertThat(cross.getX()).isCloseTo(4.0f, within(0.01f));
        assertThat(cross.getY()).isCloseTo(-3.0f, within(0.01f));
        assertThat(cross.getZ()).isCloseTo(-4.0f, within(0.01f));
        
        // 空向量叉积
        Vector3 nullCross = vector1.cross(null);
        assertThat(nullCross.getX()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("向量加法")
    void testAddition() {
        Vector3 result = vector1.add(vector2);
        // (3,4,0) + (1,0,1) = (4,4,1)
        assertThat(result.getX()).isEqualTo(4);
        assertThat(result.getY()).isEqualTo(4);
        assertThat(result.getZ()).isEqualTo(1);
        
        // 与零向量相加
        Vector3 withZero = vector1.add(zero);
        assertThat(withZero.getX()).isEqualTo(3);
        
        // 空向量加法
        Vector3 nullAdd = vector1.add(null);
        assertThat(nullAdd.getX()).isEqualTo(3);
    }
    
    @Test
    @DisplayName("向量减法")
    void testSubtraction() {
        Vector3 result = vector1.subtract(vector2);
        // (3,4,0) - (1,0,1) = (2,4,-1)
        assertThat(result.getX()).isEqualTo(2);
        assertThat(result.getY()).isEqualTo(4);
        assertThat(result.getZ()).isEqualTo(-1);
        
        // 与零向量相减
        Vector3 withZero = vector1.subtract(zero);
        assertThat(withZero.getX()).isEqualTo(3);
        
        // 空向量减法
        Vector3 nullSubtract = vector1.subtract(null);
        assertThat(nullSubtract.getX()).isEqualTo(3);
    }
    
    @Test
    @DisplayName("向量缩放")
    void testScale() {
        Vector3 scaled = vector1.scale(2);
        assertThat(scaled.getX()).isEqualTo(6);
        assertThat(scaled.getY()).isEqualTo(8);
        assertThat(scaled.getZ()).isEqualTo(0);
        
        // 缩放为零
        Vector3 scaledZero = vector1.scale(0);
        assertThat(scaledZero.getX()).isEqualTo(0);
        
        // 负数缩放
        Vector3 scaledNegative = vector1.scale(-1);
        assertThat(scaledNegative.getX()).isEqualTo(-3);
    }
    
    @Test
    @DisplayName("计算向量夹角")
    void testAngleTo() {
        // 相同向量的夹角为0
        float angle = vector1.angleTo(vector1);
        assertThat(angle).isCloseTo(0.0f, within(0.01f));
        
        // 垂直向量的夹角为π/2
        Vector3 perpendicular = new Vector3(0, 1, 0);
        Vector3 horizontal = new Vector3(1, 0, 0);
        float anglePerp = perpendicular.angleTo(horizontal);
        assertThat(anglePerp).isCloseTo((float) Math.PI / 2, within(0.01f));
        
        // 反向向量的夹角为π
        Vector3 opposite = vector1.scale(-1);
        float angleOpposite = vector1.angleTo(opposite);
        assertThat(angleOpposite).isCloseTo((float) Math.PI, within(0.05f));
        
        // 空向量夹角
        assertThat(vector1.angleTo(null)).isEqualTo(0);
    }
    
    @Test
    @DisplayName("向量边界值测试")
    void testBoundaryValues() {
        // 很小的向量
        Vector3 tiny = new Vector3(0.0001f, 0.0001f, 0.0001f);
        assertThat(tiny.length()).isGreaterThan(0);
        
        // 很大的向量
        Vector3 large = new Vector3(10000, 10000, 10000);
        assertThat(large.length()).isGreaterThan(0);
        
        // 负数向量
        Vector3 negative = new Vector3(-1, -2, -3);
        assertThat(negative.length()).isCloseTo(
            (float) Math.sqrt(14), within(0.01f)
        );
    }
    
    @Test
    @DisplayName("向量字符串表示")
    void testToString() {
        String result = vector1.toString();
        assertThat(result).contains("Vector3");
        assertThat(result).contains("3.00");
        assertThat(result).contains("4.00");
    }
}
