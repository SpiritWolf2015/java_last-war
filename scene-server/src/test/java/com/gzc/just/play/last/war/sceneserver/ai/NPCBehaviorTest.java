package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * NPC 行为系统测试
 * 测试范围：初始化、状态转换、行为树等
 */
@DisplayName("NPC 行为系统测试")
public class NPCBehaviorTest {

    private NPCBehavior npcBehavior;
    private NPC npc;

    @BeforeEach
    void setUp() {
        npc = new NPC();
        npc.setNpcId(1);
        npc.setName("默认NPC");
        npc.setPosition(new Position(0, 0, 0));
        npcBehavior = new NPCBehavior(npc);
    }

    @Test
    @DisplayName("初始化 NPC 行为")
    void testInitialize() {
        assertThat(npcBehavior).isNotNull();
        assertThat(npcBehavior.getCurrentState()).isNotNull();
    }

    @Test
    @DisplayName("NPC 空闲状态")
    void testIdleState() {
        npcBehavior.setState("IDLE");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("IDLE");
    }

    @Test
    @DisplayName("NPC 巡逻状态")
    void testPatrolState() {
        npcBehavior.setState("PATROL");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("PATROL");
    }

    @Test
    @DisplayName("NPC 战斗状态")
    void testCombatState() {
        npcBehavior.setState("COMBAT");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("COMBAT");
    }

    @Test
    @DisplayName("NPC 逃离状态")
    void testFleeState() {
        npcBehavior.setState("FLEE");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("FLEE");
    }

    @Test
    @DisplayName("设置巡逻范围")
    void testSetPatrolRange() {
        npcBehavior.setPatrolRange(50);
        assertThat(npcBehavior.getPatrolRange()).isEqualTo(50);
    }

    @Test
    @DisplayName("设置巡逻点")
    void testSetPatrolPoints() {
        Position p1 = new Position(0, 0, 0);
        Position p2 = new Position(10, 0, 0);
        
        npcBehavior.addPatrolPoint(p1);
        npcBehavior.addPatrolPoint(p2);
        
        assertThat(npcBehavior.getPatrolPoints()).hasSize(2);
    }

    @Test
    @DisplayName("状态转换：空闲到巡逻")
    void testTransitionIdleToPatrol() {
        npcBehavior.setState("IDLE");
        npcBehavior.setState("PATROL");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("PATROL");
    }

    @Test
    @DisplayName("状态转换：巡逻到战斗")
    void testTransitionPatrolToCombat() {
        npcBehavior.setState("PATROL");
        npcBehavior.setState("COMBAT");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("COMBAT");
    }

    @Test
    @DisplayName("状态转换：战斗到逃离")
    void testTransitionCombatToFlee() {
        npcBehavior.setState("COMBAT");
        npcBehavior.setState("FLEE");
        assertThat(npcBehavior.getCurrentState()).isEqualTo("FLEE");
    }

    @Test
    @DisplayName("设置 AI 范围")
    void testSetAIRange() {
        npcBehavior.setAIRange(30);
        assertThat(npcBehavior.getAIRange()).isEqualTo(30);
    }

    @Test
    @DisplayName("行为树执行")
    void testBehaviorTreeExecution() {
        npcBehavior.setState("IDLE");
        npcBehavior.executeBehaviorTree();
        assertThat(npcBehavior.isExecuting()).isTrue();
    }

    @Test
    @DisplayName("事件通知")
    void testEventNotification() {
        npcBehavior.notifyEvent("PLAYER_DETECTED");
        assertThat(npcBehavior.getLastEvent()).isEqualTo("PLAYER_DETECTED");
    }

    @Test
    @DisplayName("检测玩家")
    void testDetectPlayer() {
        npcBehavior.setAIRange(100);
        boolean detected = npcBehavior.detectPlayer(new Position(50, 0, 0));
        assertThat(detected).isTrue();
    }

    @Test
    @DisplayName("玩家超出范围")
    void testPlayerOutOfRange() {
        npcBehavior.setAIRange(10);
        boolean detected = npcBehavior.detectPlayer(new Position(100, 0, 0));
        assertThat(detected).isFalse();
    }

    @Test
    @DisplayName("计算下一个巡逻点")
    void testCalculateNextPatrolPoint() {
        npcBehavior.addPatrolPoint(new Position(0, 0, 0));
        npcBehavior.addPatrolPoint(new Position(10, 0, 0));
        
        Position next = npcBehavior.getNextPatrolPoint();
        assertThat(next).isNotNull();
    }

    @Test
    @DisplayName("更新 NPC 行为")
    void testUpdateBehavior() {
        npcBehavior.updateBehavior(16); // 16ms delta
        assertThat(npcBehavior.isActive()).isTrue();
    }

    @Test
    @DisplayName("停止执行")
    void testStopBehavior() {
        npcBehavior.executeBehaviorTree();
        npcBehavior.stopBehavior();
        assertThat(npcBehavior.isExecuting()).isFalse();
    }

    @Test
    @DisplayName("死亡状态处理")
    void testDeadStateHandling() {
        npcBehavior.setState("DEAD");
        npcBehavior.handleDeath();
        assertThat(npcBehavior.isDead()).isTrue();
    }

    @Test
    @DisplayName("复活状态处理")
    void testReviveStateHandling() {
        npcBehavior.setState("DEAD");
        npcBehavior.revive();
        assertThat(npcBehavior.isDead()).isFalse();
    }

    @Test
    @DisplayName("清理资源")
    void testCleanup() {
        npcBehavior.cleanup();
        assertThat(npcBehavior.isActive()).isFalse();
    }
}
