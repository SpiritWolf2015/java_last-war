package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUsingSkillCondition;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.process.SkillManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("技能管理器测试")
class SkillManagerTest {

    @Mock
    private GameUnit mockOwner;

    @Mock
    private SkillListener mockListener;

    @Mock
    private BattleCapabilityBundle mockCombatAccess;

    private UnitSkillManagerAccess skillManager;

    private Skill testSkill1;

    private Skill testSkill2;

    private Skill testSkill3;

    @BeforeEach
    void setUp() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        when(mockOwner.getCurrentMana()).thenReturn(200);
        when(mockOwner.getCurrentHealth()).thenReturn(1000);
        when(mockCombatAccess.consumeHealth(any(), anyInt(), any())).thenReturn(true);

        skillManager = new SkillManager(mockOwner, null,
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                QuerySupport.skillFactory(),
            new ProcessGameUnitQueryDao(), BattleValueFactoryServices.DAO);

        testSkill1 = createSkill(1, "火球术", SkillType.SINGLE_TARGET, 1, 50, 5000);
        testSkill2 = createSkill(2, "治疗术", SkillType.HEAL, 1, 30, 3000);
        testSkill3 = createSkill(3, "群体冰冻", SkillType.AOE, 1, 100, 10000);

        // 确保不在冷却
        testSkill1.resetCooldown();
        testSkill2.resetCooldown();
        testSkill3.resetCooldown();
    }

    private Skill createSkill(int id, String name, SkillType type, int level, int manaCost, int cooldownMs) {
        SkillConfig cfg = new SkillConfig(id, name, new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(type);
        cfg.setSkillLevel(level);
        cfg.setManaCost(manaCost);
        cfg.setCooldownTime(cooldownMs);

        // 测试不关心完整状态机，全部设为瞬发
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setHealthCost(0);

        // 单元测试里不做 target 校验
        cfg.setRequiresTarget(false);

        return new Skill(cfg, mockOwner, QuerySupport.access());
    }

    private static Hero createBattleHero(long heroGuid, long playerGuid, BattleSession session) {
        Hero hero =
            new Hero(heroGuid, playerGuid, 13001, "SkillStateHero", "P1", GameObjectCamp.CAMP_1, 1000, 100,
                session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        return hero;
    }

    private static final class Recording {
        private final BattleSession session;

        private final java.util.List<String> curCpNotifications = new java.util.ArrayList<>();

        private final java.util.List<Long> notifySkillInfoHeroGuids = new java.util.ArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            // 通知句柄已改为后置 bind，录制入口 SHALL 经 spy 注入实际承载者。
            BattleNotifyGatewayImpl spy = spy(session.getNotifyGateway());
            doAnswer(invocation -> {
                curCpNotifications.add(invocation.getArgument(0) + ":"
                    + invocation.getArgument(1) + ":" + invocation.getArgument(2));
                return null;
            }).when(spy).notifyCurCp(anyLong(), anyInt(), anyInt());
            doAnswer(invocation -> {
                notifySkillInfoHeroGuids.add(invocation.getArgument(0));
                return null;
            }).when(spy).notifySkillInfoChanged(anyLong());
            ((BattleNotifyGatewayHandle) session.getCapabilityBundle().getNotifyGateway())
                .bindNotifyGateway(spy);
        }
    }

    private static SkillConfig buildSelfSkillWithTimings(int skillId,

        int cooldownMs,
        int prepareMs,
        int releaseMs,
        int usingMs,
        int lastingMs,
        List<EffectConfig> effects) {
        SkillConfig cfg = new SkillConfig(skillId, "skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(cooldownMs);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(prepareMs <= 0);
        cfg.setPrepareDuration(prepareMs);
        cfg.setReleaseDuration(releaseMs);
        cfg.setUsingDuration(usingMs);
        cfg.setLastingDuration(lastingMs);
        cfg.setEffects(effects);
        return cfg;
    }

    private static EffectConfig buildSelfHealEffect(int effectId, boolean cooldownEnabled) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("heal-" + effectId);
        cfg.setEffectType(EffectType.HEAL);
        cfg.setTargetType(TargetType.SELF);
        cfg.setBaseValue(1);
        cfg.setTriggerChance(1.0f);
        cfg.setCooldownEnabled(cooldownEnabled);
        return cfg;
    }

    private static EffectConfig buildLeadingEffect(int effectId, int durationMs) {
        return buildLeadingEffect(effectId, durationMs, false);
    }

    private static EffectConfig buildLeadingEffect(int effectId, int durationMs, boolean checkTargetState) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("leading-" + effectId);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setTargetType(TargetType.SELF);
        cfg.setDuration(durationMs);
        cfg.setLeadingCheckTargetState(checkTargetState);
        cfg.setTriggerChance(1.0f);
        return cfg;
    }

    @Test
    @DisplayName("测试技能学习")
    void testSkillLearning() {
        skillManager.learnSkill(testSkill1);

        assertEquals(1, skillManager.getSkillCount());
        assertEquals(testSkill1, skillManager.getSkill(1));

        skillManager.learnSkill(testSkill2);
        skillManager.learnSkill(testSkill3);

        assertEquals(3, skillManager.getSkillCount());
        assertEquals(testSkill2, skillManager.getSkill(2));
        assertEquals(testSkill3, skillManager.getSkill(3));

        // 重复学习不会增加
        skillManager.learnSkill(testSkill1);
        assertEquals(3, skillManager.getSkillCount());

        // null 技能忽略
        skillManager.learnSkill(null);
        assertEquals(3, skillManager.getSkillCount());
    }

    @Test
    @DisplayName("测试技能遗忘")
    void testSkillForgetting() {
        skillManager.learnSkill(testSkill1);
        skillManager.learnSkill(testSkill2);
        skillManager.learnSkill(testSkill3);
        assertEquals(3, skillManager.getSkillCount());

        skillManager.forgetSkill(2);
        assertEquals(2, skillManager.getSkillCount());
        assertNull(skillManager.getSkill(2));

        // 遗忘不存在的技能不影响
        skillManager.forgetSkill(99);
        assertEquals(2, skillManager.getSkillCount());
    }

    @Test
    @DisplayName("测试技能升级")
    void testSkillUpgrading() {
        skillManager.learnSkill(testSkill1);

        int initialLevel = testSkill1.getSkillLevel();
        skillManager.upgradeSkill(1, 2);
        assertEquals(initialLevel + 2, testSkill1.getSkillLevel());

        // 升级不存在的技能不应抛异常
        skillManager.upgradeSkill(99, 1);
        assertEquals(initialLevel + 2, testSkill1.getSkillLevel());
    }

    @Test
    @DisplayName("测试技能释放条件检查")
    void testSkillCastConditionCheck() {
        skillManager.learnSkill(testSkill1);

        when(mockOwner.getCurrentMana()).thenReturn(200);
        assertTrue(skillManager.canCastSkill(1));

        // 魔力不足
        when(mockOwner.getCurrentMana()).thenReturn(10);
        assertFalse(skillManager.canCastSkill(1));

        // 不存在的技能
        assertFalse(skillManager.canCastSkill(99));
    }

    @Test
    @DisplayName("测试技能释放与魔力消耗")
    void testSkillCastingConsumesMana() {
        when(mockOwner.getBattleSession()).thenReturn(mockCombatAccess);

        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        skillManager.learnSkill(testSkill1);

        long initialCastTime = skillManager.getLastSkillCastTime();

        when(mockOwner.getCurrentMana()).thenReturn(200);
        assertTrue(skillManager.castSkill(1));

        assertTrue(skillManager.getLastSkillCastTime() > initialCastTime);
        verify(mockCombatAccess, times(1)).restoreMana(mockOwner, -50);

        // 魔力不足时释放失败
        GameUnit lowManaOwner = mock(GameUnit.class);
        when(lowManaOwner.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(lowManaOwner.getCurrentMana()).thenReturn(10);
        when(lowManaOwner.getCurrentHealth()).thenReturn(1000);
        UnitSkillManagerAccess lowManaSkillManager = new SkillManager(lowManaOwner, null,
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                QuerySupport.skillFactory(), new ProcessGameUnitQueryDao(), BattleValueFactoryServices.DAO);

        Skill lowManaSkill = createSkill(1, "火球术", SkillType.SINGLE_TARGET, 1, 50, 5000);
        lowManaSkillManager.learnSkill(lowManaSkill);

        assertFalse(lowManaSkillManager.castSkill(1));
    }

    @Test
    @DisplayName("测试冷却管理")
    void testCooldownManagement() {
        skillManager.learnSkill(testSkill1);

        assertTrue(skillManager.castSkill(1));
        assertTrue(skillManager.getSkillCooldown(1) > 0);

        skillManager.resetSkillCooldown(1);
        assertEquals(0, skillManager.getSkillCooldown(1));

        assertTrue(skillManager.castSkill(1));
        List<Skill> skillsInCooldown = skillManager.getSkillsInCooldown();
        assertEquals(1, skillsInCooldown.size());
        assertEquals(testSkill1, skillsInCooldown.get(0));
    }

    @Test
    @DisplayName("对齐 C++ DoCoolDown：非普攻技能支持冷却缩减（eEffectCate_CooldownReduce）")
    void testSkillCooldownReducePermille() {
        SkillConfig cfg = new SkillConfig(11, "减CD技能", new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        when(mockOwner.getCooldownReducePermille()).thenReturn(200); // 20% 冷却缩减

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        // 1000ms * (1 - 0.2) = 800ms
        assertEquals(800, s.getRemainingCooldown(1000));
    }

    @Test
    @DisplayName("对齐 C++ DoCoolDown：普攻 CD 在短窗口内累加整周期")
    void testNormalAttackCooldownAccumulateWithinWindow() {
        SkillConfig cfg = new SkillConfig(12, "普攻", new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(200);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        // 对齐 C++：DoCoolDown 使用“时间系数”=attackSpeed（越小越快）。
        // 这里 mock 仍沿用历史 Java 单位：100=基准（百分比），内部会归一化成 1000=基准（千分比）。
        // 50 -> 500permille：意味着 (cooldown+release) 缩短为一半。
        when(mockOwner.getAttackSpeed()).thenReturn(50);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());

        // 第一次：release 完成后才进入 CD；standCooldown=(1000+200)*500/1000=600，cdEnd=1600
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertEquals(0, s.getRemainingCooldown(1000), "release 完成前不应提前进 CD");
        s.heartBeat(1200, 200);
        assertEquals(400, s.getRemainingCooldown(1200));

        // 第二次：在旧 cdEnd(1600) 后很短窗口内重新起手，并在 1849 完成 release，仍会累加整周期，cdEnd=2200
        assertTrue(s.startCast(1649, null, 0, 0, 0));
        assertEquals(0, s.getRemainingCooldown(1649), "第二次 release 完成前同样不应提前进 CD");
        s.heartBeat(1849, 200);
        assertEquals(351, s.getRemainingCooldown(1849));

        // 第三次：如果离上一次 cdEnd 太久，则 release 完成后按 begin+standCooldown 重新计算，cdEnd=3100
        assertTrue(s.startCast(2500, null, 0, 0, 0));
        assertEquals(0, s.getRemainingCooldown(2500), "第三次 release 完成前也不应提前进 CD");
        s.heartBeat(2700, 200);
        assertEquals(400, s.getRemainingCooldown(2700));

    }

    @Test
    @DisplayName("移动前置校验：running 技能允许移动则直接通过")
    void testTryPrepareForMoveAllowedByRunningSkill() {
        Skill movingAllowed = mock(Skill.class);
        when(movingAllowed.getSkillId()).thenReturn(101);
        when(movingAllowed.isRunning()).thenReturn(true);
        when(movingAllowed.canMoveWhileRunning()).thenReturn(true);

        skillManager.learnSkill(movingAllowed);

        assertTrue(skillManager.tryPrepareForMove());
        verify(movingAllowed, never()).tryCancelForMove();
    }

    @Test
    @DisplayName("移动前置校验：running 技能不允许移动时尝试取消")
    void testTryPrepareForMoveCancelRunningSkill() {
        Skill needCancel = mock(Skill.class);
        when(needCancel.getSkillId()).thenReturn(102);
        when(needCancel.isRunning()).thenReturn(true);
        when(needCancel.canMoveWhileRunning()).thenReturn(false);
        when(needCancel.tryCancelForMove()).thenReturn(true);

        skillManager.learnSkill(needCancel);

        assertTrue(skillManager.tryPrepareForMove());
        verify(needCancel, times(1)).tryCancelForMove();
    }

    @Test
    @DisplayName("移动前置校验：running 技能不可移动且不可取消时拒绝移动")
    void testTryPrepareForMoveRejectWhenCannotCancel() {
        Skill cannotCancel = mock(Skill.class);
        when(cannotCancel.getSkillId()).thenReturn(103);
        when(cannotCancel.isRunning()).thenReturn(true);
        when(cannotCancel.canMoveWhileRunning()).thenReturn(false);
        when(cannotCancel.tryCancelForMove()).thenReturn(false);

        skillManager.learnSkill(cannotCancel);

        assertFalse(skillManager.tryPrepareForMove());
        verify(cannotCancel, times(1)).tryCancelForMove();
    }

    @Test
    @DisplayName("运行中技能：进入Reliving被动态后按取消矩阵结束")
    void testRunningSkillCanceledWhenOwnerReliving() {
        SkillConfig cfg = new SkillConfig(201, "持续施法", new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertTrue(s.isRunning());

        when(mockOwner.isReliving()).thenReturn(true);
        s.heartBeat(1100, 100);

        assertFalse(s.isRunning());
        assertEquals(SkillState.END, s.getState());
    }

    @Test
    @DisplayName("运行中普攻：进入Disarm后按取消矩阵结束")
    void testRunningNormalAttackCanceledWhenDisarmed() {
        SkillConfig cfg = new SkillConfig(202, "普攻持续段",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertTrue(s.isRunning());

        when(mockOwner.isDisarmed()).thenReturn(true);
        s.heartBeat(1100, 100);

        assertFalse(s.isRunning());
        assertEquals(SkillState.END, s.getState());
    }

    @Test
    @DisplayName("普攻释放：被致盲时应拒绝起手（对齐 CheckStatus）")
    void testNormalAttackCannotStartWhenBlinded() {
        SkillConfig cfg = new SkillConfig(204, "普攻", new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        when(mockOwner.isBlinded()).thenReturn(true);

        assertFalse(s.startCast(1000, null, 0, 0, 0));
        assertFalse(s.isRunning());
    }

    @Test
    @DisplayName("运行中普攻：进入Blind后按取消矩阵结束")
    void testRunningNormalAttackCanceledWhenBlinded() {
        SkillConfig cfg = new SkillConfig(205, "普攻持续段",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertTrue(s.isRunning());

        when(mockOwner.isBlinded()).thenReturn(true);
        s.heartBeat(1100, 100);

        assertFalse(s.isRunning());
        assertEquals(SkillState.END, s.getState());
    }

    @Test
    @DisplayName("SkillTargetCate.SELF：无显式目标时应自动锁定自己")
    void testSelfTargetCateAutoLocksCaster() {
        SkillConfig cfg = new SkillConfig(206, "自目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.BUFF);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        when(mockOwner.getObjectId()).thenReturn(92001L);

        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertNotNull(s.getTarget());
        assertEquals(92001L, s.getTarget().getObjectId());
    }

    @Test
    @DisplayName("SkillTargetCate.TEAM_MEMBER：应拒绝选择自己")
    void testTeamMemberRejectsSelfTarget() {
        SkillConfig cfg = new SkillConfig(207, "队友技能(不含自己)",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.HEAL);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.TEAM_MEMBER);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        when(mockOwner.getObjectId()).thenReturn(92002L);

        assertFalse(s.startCast(1000, mockOwner, 0, 0, 0));
    }

    @Test
    @DisplayName("SkillTargetCate.ALL_FRIEND_UNIT：允许对自己释放")
    void testAllFriendUnitAllowsSelfTarget() {
        SkillConfig cfg = new SkillConfig(208, "友军技能", new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(SkillType.HEAL);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_FRIEND_UNIT);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        when(mockOwner.getObjectId()).thenReturn(92003L);

        assertTrue(s.startCast(1000, mockOwner, 0, 0, 0));
    }

    @Test
    @DisplayName("SkillTargetCate.ALL_OBJECT：允许敌方目标")
    void testAllObjectAllowsEnemyTarget() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        SkillConfig cfg = new SkillConfig(209, "全体目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setCastRange(300);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        GameUnit enemy = mock(GameUnit.class);
        when(enemy.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(mockOwner.getObjectId()).thenReturn(92004L);
        when(enemy.getObjectId()).thenReturn(92005L);
        when(mockOwner.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(enemy.getCamp()).thenReturn(GameObjectCamp.CAMP_2);
        when(mockOwner.getPosX()).thenReturn((double) (0));
        when(mockOwner.getPosY()).thenReturn((double) (0));
        when(mockOwner.getPosZ()).thenReturn((double) (0));
        when(enemy.getPosX()).thenReturn((double) (100));
        when(enemy.getPosY()).thenReturn((double) (0));
        when(enemy.getPosZ()).thenReturn((double) (0));

        assertTrue(s.startCast(1000, enemy, 0, 0, 0));
    }

    @Test
    @DisplayName("SkillTargetCate.NONE + AUTO：无目标也可起手（对齐 C++ CheckAndSetTarget）")
    void testNoneTargetCateWithAutoReleaseWayAllowsNullTarget() {
        SkillConfig cfg = new SkillConfig(210, "自动索敌技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.NONE);
        cfg.setReleaseWay(ReleaseWay.AUTO);
        cfg.setRequiresTarget(true);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
        assertNull(s.getTarget());
    }

    @Test
    @DisplayName("SkillTargetCate.NONE + NEED_TARGET：无目标应拒绝起手")
    void testNoneTargetCateWithNeedTargetReleaseWayRejectsNullTarget() {
        SkillConfig cfg = new SkillConfig(211, "锁定目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.NONE);
        cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        assertFalse(s.startCast(1000, null, 0, 0, 0));
    }

    @Test
    @DisplayName("SkillTargetCate.NONE + NO_TARGET：应强制无目标（忽略传入target）")
    void testNoneTargetCateWithNoTargetReleaseWayForcesNullTarget() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        SkillConfig cfg = new SkillConfig(212, "无目标地面技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.AOE);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.NONE);
        cfg.setReleaseWay(ReleaseWay.NO_TARGET);
        cfg.setRequiresTarget(true);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        GameUnit enemy = mock(GameUnit.class);
        when(enemy.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(mockOwner.getObjectId()).thenReturn(92006L);
        when(enemy.getObjectId()).thenReturn(92007L);
        when(mockOwner.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(enemy.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertTrue(s.startCast(1000, enemy, 0, 0, 0));
        assertNull(s.getTarget());
    }

    @Test
    @DisplayName("CheckTargetTypeCamp：AffectHero=false 时应拒绝英雄目标")
    void testTargetTypeFilterRejectsHeroWhenAffectHeroFalse() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        SkillConfig cfg = new SkillConfig(213, "禁英雄目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setAffectHero(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        GameUnit heroTarget = mock(GameUnit.class);
        when(heroTarget.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(heroTarget.getObjectType()).thenReturn(GameObjectType.HERO);

        assertFalse(s.startCast(1000, heroTarget, 0, 0, 0));
    }

    @Test
    @DisplayName("CheckTargetTypeCamp：AffectMonster=false 时应拒绝怪物/NPC目标")
    void testTargetTypeFilterRejectsMonsterWhenAffectMonsterFalse() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        SkillConfig cfg = new SkillConfig(214, "禁怪物目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setAffectMonster(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        GameUnit monsterTarget = mock(GameUnit.class);
        when(monsterTarget.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(monsterTarget.getObjectType()).thenReturn(GameObjectType.MONSTER);

        assertFalse(s.startCast(1000, monsterTarget, 0, 0, 0));
    }

    @Test
    @DisplayName("CheckTargetTypeCamp：AffectBuilding=false 时应拒绝建筑目标")
    void testTargetTypeFilterRejectsBuildingWhenAffectBuildingFalse() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        SkillConfig cfg = new SkillConfig(215, "禁建筑目标技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setAffectBuilding(false);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        GameUnit buildingTarget = mock(GameUnit.class);
        when(buildingTarget.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(buildingTarget.getObjectType()).thenReturn(GameObjectType.BUILDING);

        assertFalse(s.startCast(1000, buildingTarget, 0, 0, 0));
    }

    @Test
    @DisplayName("特殊技能分支：怒气槽位技能在非 fury state 下应拒绝起手")
    void testGasSkillRejectsWhenHeroNotInFuryRunState() {
        BattleComponent component =
            BattleSessions.createComponent(98201L, "gas-skill-not-fury", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        UnitConfigManager unitCfg = new UnitConfigManager();
        component.configLookupImpl().setUnitConfig(unitCfg);

        UnitConfig heroCfg = new UnitConfig();
        heroCfg.heroSkillList = new int[]{301, 302, 216, 217, 0, 0, 0};
        unitCfg.registerHeroConfig(9301, heroCfg);

        Hero heroCaster = mock(Hero.class);
        when(heroCaster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(heroCaster.getObjectId()).thenReturn(93011L);
        when(heroCaster.getHeroTypeId()).thenReturn(9301);
        when(heroCaster.getFuryState()).thenReturn(HeroConsts.FURY_STATE_NULL);
        when(heroCaster.getCurrentMana()).thenReturn(1000);
        when(heroCaster.getCurrentHealth()).thenReturn(1000);
        session.getCapabilityBundle().registerUnit(heroCaster);

        SkillConfig cfg = new SkillConfig(216, "怒气技能1",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, heroCaster, QuerySupport.access());
        assertFalse(s.startCast(1000, null, 0, 0, 0));
    }

    @Test
    @DisplayName("特殊技能分支：怒气槽位技能在 fury state 下允许起手")
    void testGasSkillAllowsWhenHeroInFuryRunState() {
        BattleComponent component =
            BattleSessions.createComponent(98202L, "gas-skill-in-fury", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        UnitConfigManager unitCfg = new UnitConfigManager();
        component.configLookupImpl().setUnitConfig(unitCfg);

        UnitConfig heroCfg = new UnitConfig();
        heroCfg.heroSkillList = new int[]{301, 302, 216, 217, 0, 0, 0};
        unitCfg.registerHeroConfig(9302, heroCfg);

        Hero heroCaster = mock(Hero.class);
        when(heroCaster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(heroCaster.getObjectId()).thenReturn(93021L);
        when(heroCaster.getHeroTypeId()).thenReturn(9302);
        when(heroCaster.getFuryState()).thenReturn(HeroConsts.FURY_STATE_RUN);
        when(heroCaster.getCurrentMana()).thenReturn(1000);
        when(heroCaster.getCurrentHealth()).thenReturn(1000);
        session.getCapabilityBundle().registerUnit(heroCaster);

        SkillConfig cfg = new SkillConfig(217, "怒气技能2",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill s = new Skill(cfg, heroCaster, QuerySupport.access());
        assertTrue(s.startCast(1000, null, 0, 0, 0));
    }

    @Test
    @DisplayName("读条/前摇阶段：目标超出施法距离(含1000容差)时应取消技能")
    void testCastStateCancelsWhenTargetMovesOutOfRange() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");

        SkillConfig cfg = new SkillConfig(206, "距离约束技能",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(false);
        cfg.setPrepareDuration(500);
        cfg.setReleaseDuration(500);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(true);
        cfg.setCanTargetEnemy(true);
        cfg.setCanTargetAlly(false);
        cfg.setCanTargetSelf(false);
        cfg.setCastRange(100);

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(mockOwner.getObjectId()).thenReturn(91001L);
        when(target.getObjectId()).thenReturn(91002L);
        when(mockOwner.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(target.getCamp()).thenReturn(GameObjectCamp.CAMP_2);
        when(mockOwner.getPosX()).thenReturn((double) (0));
        when(mockOwner.getPosY()).thenReturn((double) (0));
        when(mockOwner.getPosZ()).thenReturn((double) (0));
        when(target.getPosX()).thenReturn((double) (50), (double) (1300));
        when(target.getPosY()).thenReturn((double) (0), (double) (0));
        when(target.getPosZ()).thenReturn((double) (0), (double) (0));

        assertTrue(s.startCast(1000, target, 0, 0, 0));
        assertTrue(s.isRunning());
        assertEquals(SkillState.PREPARING, s.getState());

        s.heartBeat(1100, 100);

        assertFalse(s.isRunning());
        assertEquals(SkillState.END, s.getState());
    }

    @Test
    @DisplayName("USING 且不可停：移动前置校验应拒绝且技能保持运行")
    void testTryPrepareForMoveRejectWhenUsingCannotStop() {

        SkillConfig cfg = new SkillConfig(203, "不可停引导",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        EffectConfig leadingCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        leadingCfg.setEffectId(93003);
        leadingCfg.setEffectType(EffectType.LEADING);
        leadingCfg.setDuration(5000);
        leadingCfg.setEffectCanMove(false);
        leadingCfg.setEffectCanBreak(false);
        cfg.setEffects(List.of(leadingCfg));

        Skill s = new Skill(cfg, mockOwner, QuerySupport.access());
        skillManager.learnSkill(s);

        assertTrue(s.startCast(1000, null, 0, 0, 0));
        // RELEASING(0ms) -> USING
        s.heartBeat(1000, 0);
        assertEquals(SkillState.USING, s.getState());

        // USING + canStopUsing=false => 拒绝移动，技能仍保持 running
        assertFalse(skillManager.tryPrepareForMove());
        assertTrue(s.isRunning());
        assertEquals(SkillState.USING, s.getState());
    }

    @Test
    @DisplayName("release 结束前不应提前创建 effect，结束后才 begin")
    void testEffectCreationWaitsUntilReleaseFinishes() {
        BattleSession session = BattleSessions.create(98001L, "skill-release-timing");
        Hero hero = createBattleHero(98002L, 18002L, session);
        session.getCapabilityBundle().registerUnit(hero);

        Skill skill = new Skill(buildSelfSkillWithTimings(
            98011,
            1000,
            0,
            500,
            0,
            0,
            List.of(buildSelfHealEffect(98021, true))), hero, QuerySupport.access());

        try {
            assertTrue(skill.startCast(1000L, null, 0, 0, 0));
            assertEquals(SkillState.RELEASING, skill.getState());
            assertEquals(0, session.getEffectManager().getActiveEffectCount());
            assertEquals(0L, skill.getRemainingCooldown(1000L));

            skill.heartBeat(1499L, 499);
            assertEquals(SkillState.RELEASING, skill.getState());
            assertEquals(0, session.getEffectManager().getActiveEffectCount());
            assertEquals(0L, skill.getRemainingCooldown(1499L));

            skill.heartBeat(1500L, 1);
            assertEquals(1, session.getEffectManager().getActiveEffectCount(),
                "release 完成后才应把 effect 交给 EffectMgr begin");
            assertEquals(1000L, skill.getRemainingCooldown(1500L), "effect begin 后才应进入冷却");
        } finally {
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("Leading 运行中目标死亡后：技能应退出 USING，RobotUsingSkillCondition 也应失败")
    void testLeadingTargetDeathClearsSkillSyncStateForRobotUsingSkillCondition() {
        BattleSession session = BattleSessions.create(98101L, "leading-target-death");
        long playerGuid = 18101L;
        Hero hero = new Hero(98102L, playerGuid, 13001, "Caster", "P1", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        Hero target = new Hero(98103L, 28103L, 13002, "Target", "P2", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setCurrentMana(100);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(target,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, hero.getObjectId());
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);
        session.getCapabilityBundle().setLockedTarget(playerGuid, target.getObjectId());

        SkillConfig cfg = new SkillConfig(98111, "leading-target-death-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(true);
        cfg.setCanTargetEnemy(true);
        cfg.setCanTargetAlly(false);
        cfg.setCanTargetSelf(false);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setCastRange(100);
        cfg.setEffects(List.of(buildLeadingEffect(98121, 5000, true)));

        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        RobotUsingSkillCondition usingSkill = new RobotUsingSkillCondition("UsingSkill", RobotNodeDeps.create());

        try {
            assertTrue(skill.startCast(2000L, target, 0, 0, 0));
            assertEquals(SkillState.USING, skill.getState());
            assertEquals(Result.SUCCESS, usingSkill.tick(hero, 16), "引导中 RobotUsingSkillCondition 应成功");

            QuerySupport.unitQuery().getCombatAccess(target).die(target);
            session.getEffectManager().tick(2100L, 100);
            skill.heartBeat(2100L, 100);

            assertEquals(SkillState.END, skill.getState(), "Leading 目标死亡后技能应直接结束");
            assertFalse(QuerySupport.unitQuery().isInSkillSyncState(hero), "Leading 中断后应退出技能同步态");
            assertEquals(Result.FAILURE, usingSkill.tick(hero, 16),
                "技能同步态退出后 RobotUsingSkillCondition 应失败");
        } finally {
            session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("Leading 运行中锁定目标变化后：技能应退出 USING，RobotUsingSkillCondition 也应失败")
    void testLeadingLockedTargetChangeClearsSkillSyncStateForRobotUsingSkillCondition() {
        BattleSession session = BattleSessions.create(98104L, "leading-locked-target-change");
        long playerGuid = 18104L;
        Hero hero = new Hero(98105L, playerGuid, 13001, "Caster", "P1", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        Hero target = new Hero(98106L, 28106L, 13002, "Target", "P2", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setCurrentMana(100);
        Hero otherTarget =
            new Hero(98107L, 28107L, 13003, "OtherTarget", "P3", GameObjectCamp.CAMP_2, 1000, 100,
                session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(otherTarget).initialize(otherTarget);
        otherTarget.setVisible(true);
        otherTarget.setActive(true);
        otherTarget.setCurrentMana(100);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(target,
            new Position(10, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(otherTarget,
            new Position(12, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, hero.getObjectId());
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);
        session.getCapabilityBundle().registerUnit(otherTarget);
        session.getCapabilityBundle().setLockedTarget(playerGuid, target.getObjectId());

        SkillConfig cfg = new SkillConfig(98112, "leading-locked-target-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(true);
        cfg.setCanTargetEnemy(true);
        cfg.setCanTargetAlly(false);
        cfg.setCanTargetSelf(false);
        cfg.setSkillTargetCate(SkillTargetCate.ALL_OBJECT);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(5000);
        cfg.setLastingDuration(0);
        cfg.setCastRange(100);
        cfg.setEffects(List.of(buildLeadingEffect(98122, 5000, true)));

        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        RobotUsingSkillCondition usingSkill = new RobotUsingSkillCondition("UsingSkill", RobotNodeDeps.create());

        try {
            assertTrue(skill.startCast(2200L, target, 0, 0, 0));
            assertEquals(SkillState.USING, skill.getState());
            assertEquals(Result.SUCCESS, usingSkill.tick(hero, 16), "引导中 RobotUsingSkillCondition 应成功");

            session.getCapabilityBundle().setLockedTarget(playerGuid, otherTarget.getObjectId());
            session.getEffectManager().tick(2300L, 100);
            skill.heartBeat(2300L, 100);

            assertEquals(SkillState.END, skill.getState(), "锁定目标切换后技能应直接结束");
            assertFalse(QuerySupport.unitQuery().isInSkillSyncState(hero), "锁定目标变化后应退出技能同步态");
            assertEquals(Result.FAILURE, usingSkill.tick(hero, 16),
                "技能同步态退出后 RobotUsingSkillCondition 应失败");
        } finally {
            session.getCapabilityBundle().unregisterUnit(otherTarget.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("startCastSkill：资源应在 release 完成时才扣除")
    void testStartCastSkillConsumesResourcesWhenReleaseCompletes() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        Hero hero = createBattleHero(98202L, 18202L, session);
        hero.setCurrentHealth(1000);

        SkillConfig cfg = new SkillConfig(98211, "release-resource-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(30);
        cfg.setHealthCost(40);
        cfg.setCooldownTime(500);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(200);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(List.of());

        UnitSkillManagerAccess manager = new SkillManager(hero, null,
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                QuerySupport.skillFactory(),
            new ProcessGameUnitQueryDao(), BattleValueFactoryServices.DAO);
        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        manager.learnSkill(skill);

        assertTrue(manager.startCastSkill(98211, null, 0, 0, 0, 1000L));
        assertEquals(100, hero.getCurrentMana(), "起手成功但 release 未完成前不应提前扣 MP");
        assertEquals(1000, hero.getCurrentHealth(), "起手成功但 release 未完成前不应提前扣 HP");

        manager.heartBeat(1199L, 199);
        assertEquals(100, hero.getCurrentMana());
        assertEquals(1000, hero.getCurrentHealth());

        manager.heartBeat(1200L, 1);
        assertEquals(70, hero.getCurrentMana(), "release 完成时应统一扣除 MP");
        assertEquals(960, hero.getCurrentHealth(), "release 完成时应统一扣除 HP");
        assertEquals(SkillState.END, skill.getState(), "无 using/lasting 时 release 完成后应直接结束");
    }

    @Test
    @DisplayName("Skill HP 成本：currentHealth 等于 healthCost 时也应允许起手并在 release 完成后扣到 0")
    void testHealthCostEqualCurrentHealthIsAllowed() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        Hero hero = createBattleHero(98212L, 18212L, session);
        hero.setCurrentHealth(40);

        SkillConfig cfg = new SkillConfig(98213, "equal-health-cost-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(40);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(100);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(List.of());

        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        assertTrue(skill.startCast(2000L, null, 0, 0, 0), "对齐 C++：当前 HP 等于 cost 时仍应允许起手");
        assertFalse(hero.isDead(), "release 完成前不应提前因 HP 成本死亡");

        skill.heartBeat(2100L, 100);
        assertEquals(0, hero.getCurrentHealth(), "release 完成后应扣到 0");
        assertTrue(hero.isDead(), "HP 被扣到 0 后应进入死亡态");
    }

    @Test
    @DisplayName("startCastSkill：主动技能 CP 应在 release 完成时统一扣除并通知")
    void testStartCastSkillConsumesCpWhenReleaseCompletes() {
        Recording rec = new Recording(98221L, "skill-cp-consume");
        BattleSession session = rec.session;
        Hero hero = createBattleHero(98222L, 18222L, session);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 25);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setTeamCp(hero, 8);
        session.getCapabilityBundle().registerUnit(hero);

        SkillConfig cfg = new SkillConfig(98223, "release-cp-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setConsumeCp(20);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(500);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(200);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(List.of());

        UnitSkillManagerAccess manager = session.getCapabilityBundle().getSkillManager(hero.getObjectId());
        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        manager.learnSkill(skill);

        try {
            assertTrue(manager.startCastSkill(98223, null, 0, 0, 0, 1000L));
            assertEquals(25, hero.getPersonalCp(), "release 完成前不应提前扣除个人 CP");
            assertTrue(rec.curCpNotifications.isEmpty(), "release 完成前不应提前发送 NotifyCurCp");

            manager.heartBeat(1199L, 199);
            assertEquals(25, hero.getPersonalCp());
            assertTrue(rec.curCpNotifications.isEmpty());

            manager.heartBeat(1200L, 1);
            assertEquals(5, hero.getPersonalCp(), "release 完成时应统一扣除个人 CP");
            assertEquals(List.of(hero.getObjectId() + ":5:8"), rec.curCpNotifications,
                "release 完成后应补发一次 NotifyCurCp");
            assertEquals(SkillState.END, skill.getState());
        } finally {
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("startCastSkill：个人 CP 不足时应拒绝起手")
    void testStartCastSkillRejectsWhenPersonalCpInsufficient() {
        BattleSession session = BattleSessions.create(98201L, "gas-skill-not-fury");
        Hero hero = createBattleHero(98224L, 18224L, session);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 9);

        SkillConfig cfg = new SkillConfig(98225, "lack-cp-skill",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setConsumeCp(10);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(100);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(List.of());

        UnitSkillManagerAccess manager = new SkillManager(hero, null,
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                QuerySupport.skillFactory(),
            new ProcessGameUnitQueryDao(), BattleValueFactoryServices.DAO);
        Skill skill = new Skill(cfg, hero, QuerySupport.access());
        manager.learnSkill(skill);

        assertFalse(manager.startCastSkill(98225, null, 0, 0, 0, 1000L));
        assertEquals(9, hero.getPersonalCp());
        assertFalse(skill.isRunning());
    }

    @Test
    @DisplayName("普攻 release 中攻速变化：应动态回写前摇完成点并影响后续 CD")
    void testNormalAttackReleaseRewritesWhenAttackSpeedChanges() {
        SkillConfig cfg = new SkillConfig(98226, "normal-attack-release-rewrite",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(200);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        when(mockOwner.getAttackSpeed()).thenReturn(100);
        Skill skill = new Skill(cfg, mockOwner, QuerySupport.access());
        skillManager.learnSkill(skill);

        assertTrue(skill.startCast(1000L, null, 0, 0, 0));
        assertEquals(SkillState.RELEASING, skill.getState());

        when(mockOwner.getAttackSpeed()).thenReturn(200);
        skillManager.onOwnerAttackSpeedChanged(100, 200, 1100L);

        skill.heartBeat(1299L, 199);
        assertEquals(SkillState.RELEASING, skill.getState(), "攻速变慢后 release 完成点应被推迟");
        assertTrue(skill.isRunning());

        skill.heartBeat(1300L, 1);
        assertEquals(SkillState.END, skill.getState());
        assertEquals(2200L, skill.getRemainingCooldown(1300L),
            "对齐 C++：release 中攻速变化后，后续 CD 也应基于回写后的 begin/release 口径计算");
    }

    @Test
    @DisplayName("普攻冷却中攻速变化：应动态回写 remaining cooldown")
    void testNormalAttackCooldownRewritesWhenAttackSpeedChanges() {
        SkillConfig cfg = new SkillConfig(98227, "normal-attack-cd-rewrite",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(100);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        when(mockOwner.getAttackSpeed()).thenReturn(100);
        Skill skill = new Skill(cfg, mockOwner, QuerySupport.access());
        skillManager.learnSkill(skill);
        skill.updateCooldown(1000L);
        assertEquals(1100L, skill.getRemainingCooldown(1000L));

        when(mockOwner.getAttackSpeed()).thenReturn(50);
        skillManager.onOwnerAttackSpeedChanged(100, 50, 1200L);

        assertEquals(450L, skill.getRemainingCooldown(1200L),
            "对齐 C++：冷却中的普攻剩余时间应按旧/新攻速比例实时重算");
    }

    @Test
    @DisplayName("USING 应由活动 leading effect 托住，而不是按 usingDuration 提前退出")

    void testUsingStateIsDrivenByActiveUsingEffect() {

        BattleSession session = BattleSessions.create(98101L, "skill-using-effect-driven");
        Hero hero = createBattleHero(98102L, 18102L, session);
        session.getCapabilityBundle().registerUnit(hero);

        Skill skill = new Skill(buildSelfSkillWithTimings(
            98111,
            0,
            0,
            0,
            100,
            300,
            List.of(buildLeadingEffect(98121, 1000))), hero, QuerySupport.access());

        try {
            assertTrue(skill.startCast(2000L, null, 0, 0, 0));
            assertEquals(SkillState.USING, skill.getState(), "release 结束后应因活动 leading effect 进入 USING");

            skill.heartBeat(2100L, 100);
            assertEquals(SkillState.USING, skill.getState(), "即使 usingDuration 已到，活动 leading effect 仍应托住 USING");

            session.getEffectManager().tick(2500L, 500);
            skill.heartBeat(2500L, 400);
            assertEquals(SkillState.USING, skill.getState(), "leading effect 未结束前不应提前进入 LASTING");

            session.getEffectManager().tick(3000L, 500);
            skill.heartBeat(3001L, 1);
            assertEquals(SkillState.LASTING, skill.getState(), "leading effect 结束后才应从 USING 进入 LASTING");
            assertTrue(skill.isRunning());
        } finally {
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }
}
