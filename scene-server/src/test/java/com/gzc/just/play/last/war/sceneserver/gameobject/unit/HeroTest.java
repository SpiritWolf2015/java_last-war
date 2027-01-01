package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;

/**
 * Hero类的单元测试
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-25
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("英雄类测试")
class HeroTest {

    private Hero hero;

    @Mock
    private GameUnitListener mockListener;

    @Mock
    private AiBehaviorService mockAiBehaviorService;

    @BeforeEach
    void setUp() {
        hero = new Hero(
            12345L,              // objectId
            100001L,             // userId
            1,                   // heroTypeId
            "Test Hero",         // heroName
            "TestPlayer",        // nickname
            GameObjectCamp.CAMP_1, // camp
            1000,                // maxHealth
            500                  // maxMana
        );

        // 设置 mock AiBehaviorService（用于测试 Hero.onHeartBeat() 不调用 AI 逻辑）
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(hero,
            mockAiBehaviorService);
    }

    @Test
    @DisplayName("测试英雄创建和基本属性")
    void testHeroCreation() {
        // 验证基本属性
        assertEquals(12345L, hero.getObjectId());
        assertEquals(100001L, hero.getUserId());
        assertEquals(1, hero.getHeroTypeId());
        assertEquals("Test Hero", hero.getHeroName());
        assertEquals("TestPlayer", hero.getNickname());
        assertEquals(GameObjectType.HERO, hero.getObjectType());
        assertEquals(GameObjectCamp.CAMP_1, hero.getCamp());

        // 验证初始等级和经验
        assertEquals(1, hero.getLevel());
        assertEquals(0L, hero.getExperience());
        assertEquals(1000L, hero.getNextLevelExp());

        // 验证初始资源
        assertEquals(0, hero.getGold());
        assertEquals(0, hero.getGems());
        assertEquals(0, hero.getGoldSpent());
        assertEquals(0, hero.getDiamondUsed());
        assertEquals(0, hero.getVipLevel());
        assertEquals(HeroConsts.BASE_REBORN_TIMES, hero.getHeroRebornTimes());
        assertEquals(1, hero.getBuyRebornTimes());

        // 验证战斗统计
        assertEquals(0, hero.getKillStreak());
        assertEquals(0, hero.getMaxKillStreak());
        assertEquals(0, hero.getAssistCount());

        // 验证选择状态
        assertFalse(hero.isHeroChoosed());
        assertFalse(hero.isLoadComplete());
        assertFalse(hero.isOffline());

        // 验证队伍信息
        assertEquals(0, hero.getTeamId());
        assertEquals(0, hero.getBattlePosition());

        // 验证基础属性
        assertEquals(1000, hero.getMaxHealth());
        assertEquals(1000, hero.getCurrentHealth());
        assertEquals(500, hero.getMaxMana());
        assertEquals(500, hero.getCurrentMana());
    }

    @Test
    @DisplayName("测试英雄初始化")
    void testHeroInitialization() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        assertTrue(hero.isActive());
        assertTrue(hero.isAlive());
        assertFalse(hero.isDead());
    }

    @Test
    @DisplayName("测试英雄销毁")
    void testHeroDestroy() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        QuerySupport.unitQuery().getCombatAccess(hero).destroy(hero);

        assertFalse(hero.isActive());
        assertFalse(hero.isAlive());
        assertTrue(hero.isDead());
    }

    @Test
    @DisplayName("测试经验获得和升级")
    void testExperienceAndLevelUp() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 获得少量经验，不足以升级
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 500);
        assertEquals(500L, hero.getExperience());
        assertEquals(1, hero.getLevel());

        // 获得足够经验升级
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 600); // 总共1100，超过需要的1000
        assertEquals(2, hero.getLevel());
        assertEquals(100L, hero.getExperience()); // 1100 - 1000
        assertEquals(1200L, hero.getNextLevelExp()); // 1000 * 1.2

        // 验证升级带来的属性提升
        assertTrue(hero.getMaxHealth() > 1000); // 基础血量提升
        assertTrue(hero.getMaxMana() > 500); // 基础魔力提升
    }

    @Test
    @DisplayName("测试金币管理")
    void testGoldManagement() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 获得金币
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainGold(hero, 100);
        assertEquals(100, hero.getGold());

        // 消费金币
        assertTrue(QuerySupport.unitQuery().getBehaviorAccess(hero).spendGold(hero, 50));
        assertEquals(50, hero.getGold());
        assertEquals(50, hero.getGoldSpent());

        // 尝试消费超出余额的金币
        assertFalse(QuerySupport.unitQuery().getBehaviorAccess(hero).spendGold(hero, 100));
        assertEquals(50, hero.getGold());
        assertEquals(50, hero.getGoldSpent());

        // 测试负值消费
        assertFalse(QuerySupport.unitQuery().getBehaviorAccess(hero).spendGold(hero, -10));
        assertEquals(50, hero.getGold());
    }

    @Test
    @DisplayName("测试连杀和助攻")
    void testKillStreakAndAssist() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 增加连杀
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillStreak(hero);
        assertEquals(1, hero.getKillStreak());
        assertEquals(1, hero.getMaxKillStreak());

        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillStreak(hero);
        assertEquals(2, hero.getKillStreak());
        assertEquals(2, hero.getMaxKillStreak());

        // 重置连杀
        QuerySupport.unitQuery().getBehaviorAccess(hero).resetKillStreak(hero);
        assertEquals(0, hero.getKillStreak());
        assertEquals(2, hero.getMaxKillStreak()); // 最高记录保持不变

        // 添加助攻
        QuerySupport.unitQuery().getBehaviorAccess(hero).addAssist(hero);
        assertEquals(1, hero.getAssistCount());

        QuerySupport.unitQuery().getBehaviorAccess(hero).addAssist(hero);
        assertEquals(2, hero.getAssistCount());
    }

    @Test
    @DisplayName("测试选择状态")
    void testSelectionState() {
        // 测试英雄选择
        assertFalse(hero.isHeroChoosed());
        QuerySupport.unitQuery().getBehaviorAccess(hero).selectHero(hero);
        assertTrue(hero.isHeroChoosed());

        // 测试加载完成
        assertFalse(hero.isLoadComplete());
        QuerySupport.unitQuery().getBehaviorAccess(hero).completeLoading(hero);
        assertTrue(hero.isLoadComplete());

        // 测试离线状态
        assertFalse(hero.isOffline());
        hero.setOffline(true);
        assertTrue(hero.isOffline());

        hero.setOffline(false);
        assertFalse(hero.isOffline());
    }

    @Test
    @DisplayName("测试购买复活成本梯度与成功扣费")
    void testBuyRebornCostAndConsume() {
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);
        hero.setGems(20);

        assertEquals(HeroConsts.FIRST_BUY_REBORN_COST, HeroServices.SERVICE.getBuyRebornCost(hero));
        assertTrue(HeroServices.SERVICE.canBuyRebornWithCost(hero, HeroServices.SERVICE.getBuyRebornCost(hero)));
        QuerySupport.unitQuery().getBehaviorAccess(hero).applyBuyRebornSuccess(hero,
            HeroServices.SERVICE.getBuyRebornCost(hero));
        assertEquals(1, hero.getDiamondUsed());
        assertEquals(HeroConsts.BASE_REBORN_TIMES - 1, hero.getHeroRebornTimes());
        assertEquals(2, hero.getBuyRebornTimes());
        assertEquals(HeroConsts.SECOND_BUY_REBORN_COST, HeroServices.SERVICE.getBuyRebornCost(hero));

        Hero vipHero = new Hero(22345L, 200001L, 2, "Vip Hero", "VipPlayer", GameObjectCamp.CAMP_2, 1000, 500);
        QuerySupport.unitQuery().getCombatAccess(vipHero).die(vipHero);
        vipHero.setVipLevel(2);
        assertEquals(HeroConsts.VIP_FIRST_BUY_REBORN_COST, HeroServices.SERVICE.getBuyRebornCost(vipHero));
    }

    @Test
    @DisplayName("测试队伍信息设置")
    void testTeamInfo() {

        // 设置队伍ID
        hero.setTeamId(1);
        assertEquals(1, hero.getTeamId());

        // 设置战斗位置
        hero.setBattlePosition(3);
        assertEquals(3, hero.getBattlePosition());
    }

    @Test
    @DisplayName("测试战斗力计算")
    void testBattlePowerCalculation() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 初始战斗力
        double initialPower = QuerySupport.unitQuery().getBehaviorAccess(hero).calculateBattlePower(hero);
        assertTrue(initialPower > 0);
        assertEquals(initialPower, hero.getBattlePower());

        // 消费金币（代表装备提升）后战斗力应该增加
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainGold(hero, 1000);
        QuerySupport.unitQuery().getBehaviorAccess(hero).spendGold(hero, 500);

        double newPower = QuerySupport.unitQuery().getBehaviorAccess(hero).calculateBattlePower(hero);
        assertTrue(newPower > initialPower);

        // 升级后战斗力应该增加
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 2000); // 升2级
        double levelUpPower = QuerySupport.unitQuery().getBehaviorAccess(hero).calculateBattlePower(hero);
        assertTrue(levelUpPower > newPower);
    }

    @Test
    @DisplayName("测试英雄死亡和复活")
    void testHeroDeathAndRevival() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 设置一个连杀数
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillStreak(hero);
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillStreak(hero);
        assertEquals(2, hero.getKillStreak());

        // 死亡
        QuerySupport.unitQuery().getCombatAccess(hero).takeDamage(hero, 2000); // 超过最大生命值
        assertTrue(hero.isDead());
        assertEquals(0, hero.getCurrentHealth());

        // 连杀应该被重置
        assertEquals(0, hero.getKillStreak());

        // 复活
        QuerySupport.unitQuery().getBehaviorAccess(hero).reviveHero(hero, 50); // 复活时恢复50%生命值
        assertFalse(hero.isDead());
        assertEquals(500, hero.getCurrentHealth()); // 1000的50%

        // 连杀应该仍然为0（复活时重置）
        assertEquals(0, hero.getKillStreak());
    }

    @Test
    @DisplayName("测试英雄特有方法")
    void testHeroSpecificMethods() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // isHero应该返回true
        assertTrue(QuerySupport.unitQuery().isHero(hero));

        // isNPC应该返回false
        assertFalse(QuerySupport.unitQuery().isNPC(hero));
    }

    @Test
    @DisplayName("测试英雄心跳处理")
    void testHeroHeartbeat() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 正常情况下的心跳处理
        QuerySupport.unitQuery().getCombatAccess(hero).onHeartBeat(hero, currentTime, deltaTime);
        assertTrue(hero.isActive());

        // 设置为离线状态后再处理心跳
        hero.setOffline(true);
        QuerySupport.unitQuery().getCombatAccess(hero).onHeartBeat(hero, currentTime + 100, deltaTime);

        // 离线状态下应该正常处理
        assertTrue(hero.isOffline());
    }

    @Test
    @DisplayName("测试英雄toString方法")
    void testHeroToString() {
        String heroString = HeroServices.SERVICE.toDebugString(hero);

        // 验证字符串包含关键信息
        assertTrue(heroString.contains("id=12345"));
        assertTrue(heroString.contains("userId=100001"));
        assertTrue(heroString.contains("heroId=1"));
        assertTrue(heroString.contains("heroName=Test Hero"));
        assertTrue(heroString.contains("nickname=TestPlayer"));
        assertTrue(heroString.contains("level=1"));
        assertTrue(heroString.contains("hp=1000/1000"));
        assertTrue(heroString.contains("gold=0"));
        assertTrue(heroString.contains("killStreak=0"));
        assertTrue(heroString.contains("alive=true"));
        assertTrue(heroString.contains("dead=false"));
    }

    @Test
    @DisplayName("测试经验系统细节")
    void testExperienceSystemDetails() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 死亡状态下不能获得经验
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());
        long oldExp = hero.getExperience();
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 100);
        assertEquals(oldExp, hero.getExperience()); // 经验没增加

        // 离线状态下不能获得经验
        QuerySupport.unitQuery().getBehaviorAccess(hero).reviveHero(hero, 100); // 复活
        hero.setOffline(true);
        oldExp = hero.getExperience();
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 100);
        assertEquals(oldExp, hero.getExperience()); // 经验没增加

        // 恢复正常状态后可以获得经验
        hero.setOffline(false);
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 100);
        assertEquals(100L, hero.getExperience());
    }

    @Test
    @DisplayName("测试金币系统细节")
    void testGoldSystemDetails() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 死亡状态下不能获得金币
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());
        int oldGold = hero.getGold();
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainGold(hero, 100);
        assertEquals(oldGold, hero.getGold()); // 金币没增加

        // 复活后可以正常获得金币
        QuerySupport.unitQuery().getBehaviorAccess(hero).reviveHero(hero, 100);
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainGold(hero, 100);
        assertEquals(100, hero.getGold());
    }

    @Test
    @DisplayName("测试多级升级")
    void testMultipleLevelUps() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        // 一次获得大量经验，连续升级多次
        QuerySupport.unitQuery().getBehaviorAccess(hero).gainExperience(hero, 5000); // 足够升多级

        // 验证等级和经验计算正确
        assertTrue(hero.getLevel() > 1);

        // 验证属性提升
        assertTrue(hero.getMaxHealth() > 1000);
        assertTrue(hero.getMaxMana() > 500);

        // 验证经验计算：通过模拟升级过程计算预期值
        // 模拟升级流程以计算准确的经验值
        long usedExp = 0;
        long simNextLevelExp = 1000;
        for (int level = 1; level < hero.getLevel(); level++) {
            usedExp += simNextLevelExp;
            simNextLevelExp = (long) (simNextLevelExp * 1.2);
        }

        long expectedRemainingExp = 5000 - usedExp;
        long expectedNextLevelExp = simNextLevelExp;

        // 由于浮点数运算可能存在精度问题，使用容差比较
        assertEquals(expectedRemainingExp, hero.getExperience(), 1);
        assertEquals(expectedNextLevelExp, hero.getNextLevelExp(), 1);
    }

    @Test
    @DisplayName("测试Hero.onHeartBeat()不调用AiBehaviorService.heartBeat() - 任务3.3")
    void testOnHeartBeatDoesNotCallAiBehaviorServiceHeartBeat() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 调用Hero的onHeartBeat方法（Hero是玩家控制的，不应该调用AI逻辑）
        QuerySupport.unitQuery().getCombatAccess(hero).onHeartBeat(hero, currentTime, deltaTime);

        // 验证AiBehaviorService.heartBeat()没有被调用（对齐C++：英雄不需要AI逻辑）
        verify(mockAiBehaviorService, never()).heartBeat(anyLong(), anyInt());
    }

    @Test
    @DisplayName("测试Hero.onHeartBeat()在离线时不调用AiBehaviorService.heartBeat()")
    void testOnHeartBeatDoesNotCallAiBehaviorServiceWhenOffline() {
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setOffline(true);

        long currentTime = System.currentTimeMillis();
        long deltaTime = 100;

        // 调用离线Hero的onHeartBeat方法
        QuerySupport.unitQuery().getCombatAccess(hero).onHeartBeat(hero, currentTime, deltaTime);

        // 验证AiBehaviorService.heartBeat()没有被调用
        verify(mockAiBehaviorService, never()).heartBeat(anyLong(), anyInt());
    }
}
