package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * NPC类的单元测试
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-25
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NPC类测试")
class NPCTest {

    private TestNPC npc;

    @Mock
    private AiBehaviorService mockAiBehaviorService;

    @BeforeEach
    void setUp() {
        npc = new TestNPC(
            54321L,              // objectId
            100,                 // npcTypeId
            "Test Monster",      // npcName
            GameObjectCamp.CAMP_3, // camp
            800,                 // maxHealth
            200,                 // maxMana
            60.0,                // attack
            30.0,                // defense
            40.0,                // speed
            BattleSessions.create(54321L, "npc-test").getCapabilityBundle()
        );

        // 设置 mock AiBehaviorService
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(npc,
            mockAiBehaviorService);
    }

    @Test
    @DisplayName("测试NPC创建和基本属性")
    void testNPCCreation() {
        // 验证基本属性
        assertEquals(54321L, npc.getObjectId());
        assertEquals(100, npc.getNpcTypeId());
        assertEquals("Test Monster", npc.getNpcName());
        assertEquals(GameObjectType.NPC, npc.getObjectType());
        assertEquals(GameObjectCamp.CAMP_3, npc.getCamp());

        // 验证初始AI状态
        assertFalse(npc.isHasAI());
        assertEquals(0, npc.getAiState());

        // 验证基础属性
        assertEquals(800, npc.getMaxHealth());
        assertEquals(800, npc.getCurrentHealth());
        assertEquals(200, npc.getMaxMana());
        assertEquals(200, npc.getCurrentMana());
        assertEquals(60.0, npc.getAttack(), 0.001);
        assertEquals(30.0, npc.getDefense(), 0.001);
        assertEquals(40.0, QuerySupport.unitQuery().getSpeed(npc), 0.001);
    }

    @Test
    @DisplayName("测试NPC初始化")
    void testNPCInitialization() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        assertTrue(npc.isActive());
        assertTrue(npc.isAlive());
        assertFalse(npc.isDead());
    }

    @Test
    @DisplayName("测试NPC销毁")
    void testNPCDestroy() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        QuerySupport.unitQuery().getCombatAccess(npc).destroy(npc);

        assertFalse(npc.isActive());
        assertFalse(npc.isAlive());
        assertTrue(npc.isDead());
    }

    @Test
    @DisplayName("测试AI状态管理")
    void testAIStateManagement() {
        // 默认没有AI
        assertFalse(npc.isHasAI());

        // 启用AI
        QuerySupport.unitQuery().getBehaviorAccess(npc).enableAI(npc);
        assertTrue(npc.isHasAI());

        // 禁用AI
        QuerySupport.unitQuery().getBehaviorAccess(npc).disableAI(npc);
        assertFalse(npc.isHasAI());

        // 设置AI状态
        npc.setAiState(5);
        assertEquals(5, npc.getAiState());
    }

    @Test
    @DisplayName("测试AI处理")
    void testAIProcessing() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        QuerySupport.unitQuery().getBehaviorAccess(npc).enableAI(npc);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 处理心跳，应该触发AI处理
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime, deltaTime);

        // 验证AI处理被调用
        verify(mockAiBehaviorService, times(1)).heartBeat(anyLong(), anyInt());
    }

    @Test
    @DisplayName("测试死亡处理")
    void testDeathHandling() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        // 初始化前NPC应该存活
        assertTrue(npc.isAlive());
        assertFalse(npc.isDead());

        // 造成伤害导致死亡
        QuerySupport.unitQuery().getCombatAccess(npc).takeDamage(npc, 1000); // 超过最大生命值
        assertTrue(npc.isDead());
        assertEquals(0, npc.getCurrentHealth());
    }

    @Test
    @DisplayName("测试NPC特有方法")
    void testNPCSpecificMethods() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        // isHero应该返回false
        assertFalse(QuerySupport.unitQuery().isHero(npc));

        // isNPC应该返回true
        assertTrue(QuerySupport.unitQuery().isNPC(npc));
    }

    @Test
    @DisplayName("测试NPC心跳处理")
    void testNPCHeartbeat() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 正常情况下的心跳处理
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime, deltaTime);
        assertTrue(npc.isActive());

        // 死亡后的心跳处理
        QuerySupport.unitQuery().getCombatAccess(npc).die(npc);
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime + 100, deltaTime);

        // 死亡状态下心跳不会处理
        assertTrue(npc.isDead());
    }

    @Test
    @DisplayName("测试NPC toString方法")
    void testNPCToString() {
        String npcString = new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).toDebugString(npc);

        // 验证字符串包含关键信息
        assertTrue(npcString.contains("id=54321"));
        assertTrue(npcString.contains("npcId=100"));
        assertTrue(npcString.contains("npcName=Test Monster"));
        assertTrue(npcString.contains("camp=CAMP_3"));
        assertTrue(npcString.contains("hp=800/800"));
        assertTrue(npcString.contains("hasAI=false"));
        assertTrue(npcString.contains("alive=true"));

        // 启用AI后再测试
        QuerySupport.unitQuery().getBehaviorAccess(npc).enableAI(npc);
        npcString = new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).toDebugString(npc);
        assertTrue(npcString.contains("hasAI=true"));
    }

    @Test
    @DisplayName("测试AI逻辑处理")
    void testAILogicProcessing() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        // 禁用AI时，isHasAI应该返回false
        QuerySupport.unitQuery().getBehaviorAccess(npc).disableAI(npc);
        assertFalse(npc.isHasAI());

        // 启用AI时，isHasAI应该返回true
        QuerySupport.unitQuery().getBehaviorAccess(npc).enableAI(npc);
        assertTrue(npc.isHasAI());

        // 处理心跳不应抛出异常
        long currentTime = System.currentTimeMillis();
        long deltaTime = 500; // 0.5秒
        assertDoesNotThrow(() -> QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime,
            deltaTime));
    }

    @Test
    @DisplayName("测试NPC复杂场景")
    void testComplexNPCScenarios() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        QuerySupport.unitQuery().getBehaviorAccess(npc).enableAI(npc);

        // 处理一次心跳
        long currentTime = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime, 1000);

        // 验证状态
        assertTrue(npc.isActive());
        assertTrue(npc.isHasAI());

        // 死亡并验证
        QuerySupport.unitQuery().getCombatAccess(npc).die(npc);
        assertTrue(npc.isDead());
    }

    @Test
    @DisplayName("测试NPC.onHeartBeat()正确调用AiBehaviorService.heartBeat() - 任务2.5")
    void testOnHeartBeatCallsAiBehaviorServiceHeartBeat() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 调用NPC的onHeartBeat方法
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime, deltaTime);

        // 验证AiBehaviorService.heartBeat()被调用（对齐C++ CSSNPC::OnHeartBeat()中的m_pAI->HeartBeat()）
        verify(mockAiBehaviorService, times(1)).heartBeat(currentTime, (int) Math.max(0, deltaTime));
    }

    @Test
    @DisplayName("测试NPC.onHeartBeat()在NPC死亡时不调用AiBehaviorService.heartBeat()")
    void testOnHeartBeatDoesNotCallAiBehaviorServiceWhenDead() {
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);

        // 先让NPC死亡
        QuerySupport.unitQuery().getCombatAccess(npc).die(npc);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 调用死亡NPC的onHeartBeat方法
        QuerySupport.unitQuery().getCombatAccess(npc).onHeartBeat(npc, currentTime, deltaTime);

        // 验证AiBehaviorService.heartBeat()没有被调用（因为NPC已死亡，onHeartBeat直接返回）
        verify(mockAiBehaviorService, never()).heartBeat(anyLong(), anyInt());
    }

    /**
     * 测试用的NPC具体实现类
     */
    private static class TestNPC extends NPC {
        private boolean deathProcessed = false;

        public TestNPC(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleCapabilityBundle battleSession) {
            super(objectId, npcTypeId, npcName, camp, maxHealth, maxMana, attack, defense, speed,
                battleSession);
        }

        public void onDeath() {
            deathProcessed = true;
        }

        // 测试辅助方法
        public boolean isDeathProcessed() {
            return deathProcessed;
        }

        public void resetTestState() {
            deathProcessed = false;
        }
    }
}
