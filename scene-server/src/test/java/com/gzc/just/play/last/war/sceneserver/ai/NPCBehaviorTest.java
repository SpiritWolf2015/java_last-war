package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * NPCBehavior NPC行为测试
 * 
 * 测试NPC的行为树、AI状态、巡逻等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("NPCBehavior NPC行为系统测试")
@ExtendWith(MockitoExtension.class)
class NPCBehaviorTest {
    
    @Mock
    private NPC npc;
    
    @Mock
    private BehaviorTree behaviorTree;
    
    private NPCBehavior npcBehavior;
    private Position homePosition;
    
    @BeforeEach
    void setUp() {
        homePosition = new Position(100, 0, 100);
        when(npc.getPosition()).thenReturn(homePosition);
        when(npc.getHealth()).thenReturn(100);
        
        npcBehavior = new NPCBehavior(npc);
    }
    
    @Test
    @DisplayName("NPC行为初始化")
    void testInitialization() {
        assertThat(npcBehavior.getCurrentState()).isEqualTo(AIState.IDLE);
        assertThat(npcBehavior.getHomePosition()).isNotNull();
        assertThat(npcBehavior.getPatrolRadius()).isEqualTo(100f);
    }
    
    @Test
    @DisplayName("设置行为树")
    void testSetBehaviorTree() {
        npcBehavior.setBehaviorTree(behaviorTree);
        
        assertThat(npcBehavior.getBehaviorTree()).isEqualTo(behaviorTree);
        verify(behaviorTree).initialize();
    }
    
    @Test
    @DisplayName("改变AI状态")
    void testChangeState() {
        long currentTime = System.currentTimeMillis();
        npcBehavior.changeState(AIState.PATROL, currentTime);
        
        assertThat(npcBehavior.getCurrentState()).isEqualTo(AIState.PATROL);
    }
    
    @Test
    @DisplayName("不重复改变同一状态")
    void testNoRedundantStateChange() {
        long currentTime = System.currentTimeMillis();
        npcBehavior.changeState(AIState.PATROL, currentTime);
        
        AIState state1 = npcBehavior.getCurrentState();
        npcBehavior.changeState(AIState.PATROL, currentTime + 100);
        AIState state2 = npcBehavior.getCurrentState();
        
        assertThat(state1).isEqualTo(state2);
    }
    
    @Test
    @DisplayName("设置巡逻范围")
    void testSetPatrolRadius() {
        npcBehavior.setPatrolRadius(200);
        
        assertThat(npcBehavior.getPatrolRadius()).isEqualTo(200f);
    }
    
    @Test
    @DisplayName("设置追击范围")
    void testSetChaseRadius() {
        npcBehavior.setChaseRadius(400);
        
        assertThat(npcBehavior.getChaseRadius()).isEqualTo(400f);
    }
    
    @Test
    @DisplayName("设置最大追击距离")
    void testSetMaxChaseDistance() {
        npcBehavior.setMaxChaseDistance(500);
        
        assertThat(npcBehavior.getMaxChaseDistance()).isEqualTo(500f);
    }
    
    @Test
    @DisplayName("设置家园位置")
    void testSetHomePosition() {
        Position newHome = new Position(200, 0, 200);
        npcBehavior.setHomePosition(newHome);
        
        assertThat(npcBehavior.getHomePosition()).isNotNull();
        assertThat(npcBehavior.getHomePosition().getX()).isCloseTo(200, within(1));
    }
    
    @Test
    @DisplayName("负数范围自动转为0")
    void testNegativeRadiusConvertToZero() {
        npcBehavior.setPatrolRadius(-50);
        
        assertThat(npcBehavior.getPatrolRadius()).isEqualTo(0f);
    }
    
    @Test
    @DisplayName("NPC死亡时转为DEAD状态")
    void testNPCDeadStateChange() {
        when(npc.getHealth()).thenReturn(0);
        long currentTime = System.currentTimeMillis();
        
        npcBehavior.update(currentTime);
        
        // 健康值为0时应该转为DEAD状态
        assertThat(npcBehavior.getCurrentState()).isEqualTo(AIState.DEAD);
    }
    
    @Test
    @DisplayName("添加行为监听器")
    void testAddListener() {
        NPCBehavior.NPCBehaviorListener listener = mock(
            NPCBehavior.NPCBehaviorListener.class
        );
        
        npcBehavior.addListener(listener);
        
        long currentTime = System.currentTimeMillis();
        npcBehavior.changeState(AIState.PATROL, currentTime);
        
        verify(listener).onStateChanged(eq(npc), any(), any(), anyLong());
    }
    
    @Test
    @DisplayName("移除行为监听器")
    void testRemoveListener() {
        NPCBehavior.NPCBehaviorListener listener = mock(
            NPCBehavior.NPCBehaviorListener.class
        );
        
        npcBehavior.addListener(listener);
        npcBehavior.removeListener(listener);
        
        long currentTime = System.currentTimeMillis();
        npcBehavior.changeState(AIState.PATROL, currentTime);
        
        // 移除后不应该收到通知
        verify(listener, never()).onStateChanged(any(), any(), any(), anyLong());
    }
    
    @Test
    @DisplayName("销毁NPC行为系统")
    void testDestroy() {
        npcBehavior.setBehaviorTree(behaviorTree);
        npcBehavior.destroy();
        
        verify(behaviorTree).destroy();
        assertThat(npcBehavior.getBehaviorTree()).isNull();
    }
    
    @Test
    @DisplayName("执行行为树更新")
    void testBehaviorTreeUpdate() {
        when(behaviorTree.tick(anyLong())).thenReturn(BehaviorNode.Result.SUCCESS);
        npcBehavior.setBehaviorTree(behaviorTree);
        
        long currentTime = System.currentTimeMillis();
        npcBehavior.update(currentTime);
        
        verify(behaviorTree).tick(currentTime);
    }
}
