package com.gzc.just.play.last.war.sceneserver.move;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * MoveManager 移动管理器测试
 * 
 * 测试单位的移动、停止、目标追踪等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("MoveManager 移动管理系统测试")
@ExtendWith(MockitoExtension.class)
class MoveManagerTest {
    
    @Mock
    private GameUnit owner;
    
    @Mock
    private GameUnit targetUnit;
    
    private MoveManager moveManager;
    
    @BeforeEach
    void setUp() {
        when(owner.getPosition()).thenReturn(new Position(100, 0, 100));
        moveManager = new MoveManager(owner);
    }
    
    @Test
    @DisplayName("向指定方向移动")
    void testMoveInDirection() {
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 100);
        
        assertThat(moveManager.isMoving()).isTrue();
    }
    
    @Test
    @DisplayName("停止移动")
    void testStopMove() {
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 100);
        moveManager.stopMove();
        
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("移向目标位置")
    void testMoveToPosition() {
        Position target = new Position(200, 0, 100);
        moveManager.moveToPosition(target, 100);
        
        assertThat(moveManager.isMoving()).isTrue();
        assertThat(moveManager.getTargetPosition()).isEqualTo(target);
    }
    
    @Test
    @DisplayName("移向同一位置时停止移动")
    void testMoveToSamePosition() {
        Position currentPos = new Position(100, 0, 100);
        Position samePos = new Position(100.05, 0, 100.05);
        when(owner.getPosition()).thenReturn(currentPos);
        
        moveManager.moveToPosition(samePos, 100);
        
        // 距离小于0.1时停止
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("移向null位置时停止移动")
    void testMoveToNullPosition() {
        moveManager.moveToPosition(null, 100);
        
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("移向目标单位")
    void testMoveToUnit() {
        when(targetUnit.getPosition()).thenReturn(new Position(200, 0, 100));
        
        moveManager.moveToUnit(targetUnit, 10, 100);
        
        assertThat(moveManager.isMoving()).isTrue();
        assertThat(moveManager.getTargetUnit()).isEqualTo(targetUnit);
    }
    
    @Test
    @DisplayName("移向null单位时停止移动")
    void testMoveToNullUnit() {
        moveManager.moveToUnit(null, 10, 100);
        
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("获取移动速度")
    void testGetSpeed() {
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 100);
        
        assertThat(moveManager.getSpeed()).isCloseTo(100, within(1));
    }
    
    @Test
    @DisplayName("获取移动方向")
    void testGetDirection() {
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 100);
        
        Vector3 currentDir = moveManager.getDirection();
        assertThat(currentDir.getX()).isCloseTo(1, within(0.1f));
    }
    
    @Test
    @DisplayName("未移动时方向为零")
    void testGetDirectionWhenNotMoving() {
        Vector3 direction = moveManager.getDirection();
        
        assertThat(direction.getX()).isEqualTo(0);
        assertThat(direction.getY()).isEqualTo(0);
        assertThat(direction.getZ()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("获取移动摘要")
    void testGetMoveSummary() {
        String summary = moveManager.getMoveSummary();
        assertThat(summary).contains("未移动");
        
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 100);
        
        summary = moveManager.getMoveSummary();
        assertThat(summary).contains("移动中");
    }
    
    @Test
    @DisplayName("0速度时停止移动")
    void testMoveWithZeroSpeed() {
        Vector3 direction = new Vector3(1, 0, 0);
        moveManager.moveInDirection(direction, 0);
        
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("null方向时停止移动")
    void testMoveWithNullDirection() {
        moveManager.moveInDirection(null, 100);
        
        assertThat(moveManager.isMoving()).isFalse();
    }
    
    @Test
    @DisplayName("更新移动位置")
    void testUpdateMovement() {
        Vector3 direction = new Vector3(1, 0, 0).normalize();
        moveManager.moveInDirection(direction, 100);
        
        // 模拟100ms的更新
        moveManager.updateMovement(100);
        
        // 验证 setPosition 被调用过
        verify(owner, atLeast(1)).setPosition(any(Position.class));
    }
    
    @Test
    @DisplayName("未移动时更新不做任何事")
    void testUpdateMovementWhenNotMoving() {
        moveManager.updateMovement(100);
        
        // 位置不应该改变
        verify(owner, never()).setPosition(any(Position.class));
    }
}
