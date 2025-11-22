package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.assertj.core.api.Assertions.*;

/**
 * GameUnit单元测试
 * 
 * 测试 GameUnit 的基础功能，包括：
 * - 生命值管理
 * - 伤害承受
 * - 死亡处理
 * - 状态管理
 * 
 * @author AI Assistant
 * @version 1.0.0
 */
@DisplayName("GameUnit 单元测试")
public class GameUnitTest {

    private TestGameUnit gameUnit;
    private static final long TEST_OBJECT_ID = 1001L;
    private static final int TEST_MAX_HP = 100;
    private static final int TEST_MAX_MANA = 50;

    @BeforeEach
    public void setup() {
        // 创建测试用的 GameUnit 实例
        gameUnit = new TestGameUnit(
            TEST_OBJECT_ID,
            GameObjectType.UNIT_HERO,
            GameObjectCamp.CAMP_PLAYER,
            TEST_MAX_HP,    // maxHealth
            TEST_MAX_MANA,  // maxMana
            10.0,           // attack
            5.0,            // defense
            8.0             // speed
        );
        gameUnit.initialize();
    }

    @Test
    @DisplayName("测试GameUnit初始化")
    public void testGameUnitInitialization() {
        // Given: 一个初始化的GameUnit
        // When: 检查其属性
        // Then: 所有属性应该符合预期
        assertThat(gameUnit.getObjectId()).isEqualTo(TEST_OBJECT_ID);
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP);
        assertThat(gameUnit.getMaxHealth()).isEqualTo(TEST_MAX_HP);
        assertThat(gameUnit.getCurrentMana()).isEqualTo(TEST_MAX_MANA);
        assertThat(gameUnit.getMaxMana()).isEqualTo(TEST_MAX_MANA);
        assertThat(gameUnit.isAlive()).isTrue();
        assertThat(gameUnit.isDead()).isFalse();
    }

    @Test
    @DisplayName("测试生命值管理")
    public void testHealthManagement() {
        // Given: 一个满血的GameUnit
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP);

        // When: 恢复生命值
        gameUnit.restoreHealth(20);
        // Then: 生命值不应超过最大值
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP);

        // When: 生命值已满时继续恢复
        gameUnit.takeDamage(30);  // 先降低生命值
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP - 25);  // 30 - 5防御力

        gameUnit.restoreHealth(15);
        // Then: 应该正确恢复
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP - 10);
    }

    @Test
    @DisplayName("测试伤害承受")
    public void testDamageApplication() {
        // Given: 一个满血的GameUnit
        int initialHealth = gameUnit.getCurrentHealth();

        // When: 受到伤害
        gameUnit.takeDamage(30);

        // Then: 生命值应该减少（考虑防御力）
        assertThat(gameUnit.getCurrentHealth()).isLessThan(initialHealth);
        assertThat(gameUnit.isAlive()).isTrue();
        assertThat(gameUnit.isDead()).isFalse();
    }

    @Test
    @DisplayName("测试伤害计算（考虑防御力）")
    public void testDamageWithDefense() {
        // Given: 防御力为5的GameUnit
        // When: 受到30点伤害
        gameUnit.takeDamage(30);
        
        // Then: 最终伤害应该是 30 - 5 = 25（防御力1点抵消1点伤害）
        int expectedHealth = TEST_MAX_HP - 25;
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(expectedHealth);
    }

    @Test
    @DisplayName("测试死亡处理")
    public void testDeathHandling() {
        // Given: 一个活着的GameUnit
        assertThat(gameUnit.isAlive()).isTrue();
        assertThat(gameUnit.isDead()).isFalse();

        // When: 受到致命伤害
        gameUnit.takeDamage(200);  // 远超最大生命值

        // Then: 单位应该死亡
        assertThat(gameUnit.isAlive()).isFalse();
        assertThat(gameUnit.isDead()).isTrue();
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(0);
    }

    @Test
    @DisplayName("测试复活功能")
    public void testReviveUnit() {
        // Given: 一个死亡的GameUnit
        gameUnit.takeDamage(200);
        assertThat(gameUnit.isDead()).isTrue();

        // When: 复活单位（50%生命值）
        gameUnit.revive(50);

        // Then: 单位应该活跃，生命值为最大值的50%
        assertThat(gameUnit.isAlive()).isTrue();
        assertThat(gameUnit.isDead()).isFalse();
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(TEST_MAX_HP / 2);
    }

    @Test
    @DisplayName("测试状态转换")
    public void testStateTransition() {
        // Given: 一个激活的GameUnit
        assertThat(gameUnit.isAlive()).isTrue();

        // When: 死亡
        gameUnit.die();
        // Then: 状态应该改变
        assertThat(gameUnit.isDead()).isTrue();
        assertThat(gameUnit.isAlive()).isFalse();

        // When: 复活
        gameUnit.revive(100);
        // Then: 状态应该恢复
        assertThat(gameUnit.isAlive()).isTrue();
        assertThat(gameUnit.isDead()).isFalse();
    }

    @Test
    @DisplayName("测试击杀统计")
    public void testKillStatistics() {
        // Given: 两个GameUnit
        TestGameUnit victim = new TestGameUnit(
            1002L,
            GameObjectType.UNIT_NPC,
            GameObjectCamp.CAMP_ENEMY,
            50, 25, 5.0, 3.0, 6.0
        );
        
        // When: gameUnit击杀victim
        gameUnit.addKill(victim);
        
        // Then: 击杀数应该增加
        assertThat(gameUnit.getKillCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("测试最小伤害")
    public void testMinimumDamage() {
        // Given: 防御力很高的单位和防守者
        TestGameUnit defender = new TestGameUnit(
            1003L,
            GameObjectType.UNIT_NPC,
            GameObjectCamp.CAMP_ENEMY,
            100, 50, 5.0, 100.0, 8.0  // 防御力100
        );
        defender.initialize();

        // When: 受到很小的伤害
        defender.takeDamage(10);

        // Then: 应该至少造成1点伤害
        assertThat(defender.getCurrentHealth()).isLessThan(100);
    }

    @Test
    @DisplayName("测试负伤害处理")
    public void testNegativeDamage() {
        // Given: 一个GameUnit
        int initialHealth = gameUnit.getCurrentHealth();

        // When: 受到负伤害（不应该发生，但要处理）
        gameUnit.takeDamage(-10);

        // Then: 生命值不应该改变
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(initialHealth);
    }

    @Test
    @DisplayName("测试死亡后无法受伤")
    public void testNoDamageToDead() {
        // Given: 一个死亡的单位
        gameUnit.die();
        int deadHealth = gameUnit.getCurrentHealth();

        // When: 尝试对死亡的单位造成伤害
        gameUnit.takeDamage(50);

        // Then: 生命值不应该改变
        assertThat(gameUnit.getCurrentHealth()).isEqualTo(deadHealth);
    }

    @Test
    @DisplayName("测试魔力管理")
    public void testManaManagement() {
        // Given: 一个满魔力的单位
        assertThat(gameUnit.getCurrentMana()).isEqualTo(TEST_MAX_MANA);

        // When: 恢复魔力（已满）
        gameUnit.restoreMana(10);

        // Then: 不应超过最大值
        assertThat(gameUnit.getCurrentMana()).isEqualTo(TEST_MAX_MANA);

        // When: 消耗后恢复魔力
        gameUnit.setCurrentMana(20);
        gameUnit.restoreMana(15);

        // Then: 应该增加
        assertThat(gameUnit.getCurrentMana()).isEqualTo(35);
    }

    @Test
    @DisplayName("测试对象激活和停用")
    public void testActivateDeactivate() {
        // Given: 一个活跃的单位
        assertThat(gameUnit.isAlive()).isTrue();

        // When: 停用
        gameUnit.deactivate();

        // Then: 应该不再活跃
        assertThat(gameUnit.isAlive()).isFalse();

        // When: 激活
        gameUnit.activate();

        // Then: 应该恢复活跃
        assertThat(gameUnit.isAlive()).isTrue();
    }

    @Test
    @DisplayName("测试单位目标设置")
    public void testTargetSetting() {
        // Given: 两个单位
        TestGameUnit target = new TestGameUnit(
            1004L,
            GameObjectType.UNIT_NPC,
            GameObjectCamp.CAMP_ENEMY,
            50, 25, 5.0, 3.0, 6.0
        );

        // When: 设置目标
        gameUnit.setTarget(target);

        // Then: 目标应该被设置
        assertThat(gameUnit.getCurrentTarget()).isEqualTo(target);

        // When: 清除目标
        gameUnit.setTarget(null);

        // Then: 目标应该被清除
        assertThat(gameUnit.getCurrentTarget()).isNull();
    }

    @Test
    @DisplayName("测试死亡计数")
    public void testDeathCount() {
        // Given: 一个单位
        assertThat(gameUnit.getDeathCount()).isEqualTo(0);

        // When: 多次死亡
        gameUnit.die();
        gameUnit.revive(100);
        gameUnit.die();

        // Then: 死亡次数应该增加
        assertThat(gameUnit.getDeathCount()).isGreaterThan(1);
    }

    /**
     * 测试用的GameUnit实现类
     */
    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                          int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 实现检查死亡状态的逻辑
        }
    }
}
