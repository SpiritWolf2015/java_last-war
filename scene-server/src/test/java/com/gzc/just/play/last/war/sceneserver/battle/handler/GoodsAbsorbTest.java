package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GoodsSlotTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsComposeUpConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsCostType;
import com.gzc.just.play.last.war.sceneserver.config.GoodsEffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

@ExtendWith(MockitoExtension.class)
@DisplayName("Buy/Use/Absorb 消息处理最小闭环")
class GoodsAbsorbTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession battleSession;

    @Mock
    private BattleNotifyService notifyService;

    /** 批 1 迁出的道具消息服务。 */
    private BattleGoodsMessageService goodsHandler;

    /** 使用道具时复用技能释放链路的战斗服务 mock，供 verify(attack) 直接校验。 */
    private BattleCombatAppService battleCombatAppService;

    /** 批 3 迁出的特殊行为消息服务。 */
    private BattleSpecialActionMessageService specialActionHandler;

    /** 进程级单例在容器场景由 factory 注入；mock session 场景显式给一份真实配置。 */
    private final UnitConfigManager unitCfg = new UnitConfigManager();

    /** 首批 DAO 化后规则服务的槽位数据源，测试英雄 SHALL 注册到本表。 */
    private final UnitTable unitTable = new UnitTable();

    @BeforeEach
    void setUp() {
        lenient().when(battleSession.notifyService()).thenReturn(notifyService);

        BattleCommandExecutor battleCommandExecutor = new BattleCommandExecutor();
        ReflectionTestUtils.setField(battleCommandExecutor, "battleService", battleService);
        ReflectionTestUtils.setField(battleCommandExecutor, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);

        BattleGoodsService battleGoodsService = new BattleGoodsService();
        ReflectionTestUtils.setField(battleGoodsService, "battleCommandExecutor", battleCommandExecutor);

        BattleSpecialActionAppService battleSpecialActionAppService = new BattleSpecialActionAppService();
        ReflectionTestUtils.setField(battleSpecialActionAppService, "battleCommandExecutor", battleCommandExecutor);
        specialActionHandler = new BattleSpecialActionMessageService(battleSpecialActionAppService);

        battleCombatAppService =
            org.mockito.Mockito.mock(BattleCombatAppService.class);
        goodsHandler = new BattleGoodsMessageService(battleGoodsService, battleCombatAppService);

        // 进程级单例在容器场景由 factory 注入；mock session 场景显式给一份真实配置
        lenient().when(battleSession.getCapabilityBundle()
            .getPassiveSkillConfig()).thenReturn(new PassiveSkillConfigManager());
        lenient().when(battleSession.getCapabilityBundle().getUnitConfig()).thenReturn(unitCfg);

        battleSession.getCapabilityBundle().getPassiveSkillConfig().clearAll();

        lenient().when(battleInfo.getBattleId()).thenReturn(101L);
        lenient().when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        lenient().when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);
        lenient().when(battleSession.getGoodsRuleService())
            .thenReturn(new BattleGoodsRuleService(TestBundles.from(new TestCapabilitySource(battleSession)),
                TestBundles.from(new TestCapabilitySource(battleSession)),
                TestBundles.from(new TestCapabilitySource(battleSession)),
                new GoodsSlotTable(unitTable)));
    }

    @Test
    @DisplayName("AskBuyGoods：应按 GoodsCfg 扣真实 CP、写入物品槽并同步 CurCP")
    void buyGoodsShouldConsumeRealCpAndUpdateGoodsSlotInBattleCommand() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 3);

        GoodsBuyConfig goodsCfg = new GoodsBuyConfig();
        goodsCfg.skillId = 9566;
        goodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 2;
        unitCfg.registerGoodsBuyConfig(5566, goodsCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 5566);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(5566, new HeroService().getGoodsTypeIdAt(hero, 0));
        assertEquals(9566, new HeroService().getGoodsSkillIdAt(hero, 0));
        assertEquals(1, new HeroService().getGoodsCountAt(hero, 0));

        assertEquals(1, hero.getPersonalCp());
        verify(battleSession).notifyCurCp(1001L, 1, 0);
        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);

    }

    @Test
    @DisplayName("AskBuyGoods：应同步物品属性效果并挂上 goods passive")
    void buyGoodsShouldApplyGoodsEffectsAndMountGoodsPassive() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 5);

        // 真实 session 持有进程级单例（容器场景由 factory 注入），保证注册与读取是同一份
        BattleSession realSession = BattleSessions.create(5001L, "goods-passive");
        lenient().when(battleSession.getCapabilityBundle().getPassiveSkillConfig()).thenReturn(realSession
            .getCapabilityBundle().getPassiveSkillConfig());

        int passiveSkillId = 98501;
        PassiveSkillConfig passiveCfg = new PassiveSkillConfig();
        passiveCfg.setPassiveSkillId(passiveSkillId);
        new PassiveSkillConfigService().addTriggerType(passiveCfg, PassiveSkillTriggerType.MOVE);
        battleSession.getCapabilityBundle().getPassiveSkillConfig().register(passiveCfg);

        GoodsBuyConfig goodsCfg = new GoodsBuyConfig();
        goodsCfg.skillId = 9588;
        goodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 1;
        GoodsEffectConfig attackEffect = new GoodsEffectConfig();
        attackEffect.attrType = 5;
        attackEffect.value = 15;
        goodsCfg.effects.add(attackEffect);
        GoodsEffectConfig hpEffect = new GoodsEffectConfig();
        hpEffect.attrType = 11;
        hpEffect.value = 120;
        goodsCfg.effects.add(hpEffect);
        goodsCfg.passiveSkillIds.add(passiveSkillId);
        unitCfg.registerGoodsBuyConfig(5588, goodsCfg);

        PassiveSkillManager realPassiveManager = realSession.getPassiveSkillManager();
        when(battleSession.getPassiveSkillManager()).thenReturn(realPassiveManager);
        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 5588);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(115, hero.getPhysicalAttack(), "物品 `sGoodsEffect[PhyAttack]` 应在买入时生效");
        assertEquals(1120, hero.getMaxHealth(), "物品 `sGoodsEffect[MaxHP]` 应在买入时抬高最大生命值");
        assertTrue(new HeroService().getGoodsPassiveUniqueId(hero, passiveSkillId) > 0,
            "goods passive uniqueId 应写入 Hero 运行态");
        assertEquals(1, realPassiveManager.snapshotInstances().size(),
            "goods passive 应通过 PassiveSkillManager 真正挂到英雄身上");

        goodsHandler.handleSellGoods(1L, 0);
        commandCaptor.getAllValues().get(1).execute(battleSession);
        realPassiveManager.tick(System.currentTimeMillis(), 0);

        assertEquals(100, hero.getPhysicalAttack(), "卖出最后一件后，物品攻击加成应回退");
        assertEquals(1000, hero.getMaxHealth(), "卖出最后一件后，物品生命加成应回退");
        assertEquals(0L, new HeroService().getGoodsPassiveUniqueId(hero, passiveSkillId),
            "最后一件离槽后 goods passive uniqueId 应被清理");
        assertEquals(0, realPassiveManager.snapshotInstances().size(), "最后一件离槽后 goods passive 应从管理器卸载");
    }

    @Test
    @DisplayName("AskBuyGoods：rate 类物品效果应让 value 与 percent 同时生效")
    void buyGoodsShouldApplyRateValueAndPercentTogether() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 5);
        new GameUnitWriteDao().setCritRate(hero, 0);

        GoodsBuyConfig goodsCfg = new GoodsBuyConfig();
        goodsCfg.skillId = 9590;
        goodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 1;
        GoodsEffectConfig critEffect = new GoodsEffectConfig();
        critEffect.attrType = 23;
        critEffect.value = 120;
        critEffect.percent = 80;
        goodsCfg.effects.add(critEffect);
        unitCfg.registerGoodsBuyConfig(5590, goodsCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 5590);
        commandCaptor.getValue().execute(battleSession);

        assertEquals(200, hero.getCritRate(), "rate 类 goods effect 应同时叠加 value + percent");

        goodsHandler.handleSellGoods(1L, 0);
        commandCaptor.getAllValues().get(1).execute(battleSession);

        assertEquals(0, hero.getCritRate(), "卖出后应完整回退 value + percent 的联合加成");
    }

    @Test
    @DisplayName("Goods passive：同被动 ID 不应重复挂载，最后一件离槽时才卸载")
    void goodsPassiveShouldDeduplicateAndOnlyRemoveOnLastGoods() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 10);

        // 真实 session 持有进程级单例（容器场景由 factory 注入），保证注册与读取是同一份
        BattleSession realSession = BattleSessions.create(5002L, "goods-passive-dedupe");
        lenient().when(battleSession.getCapabilityBundle().getPassiveSkillConfig()).thenReturn(realSession
            .getCapabilityBundle().getPassiveSkillConfig());

        int passiveSkillId = 98502;
        PassiveSkillConfig passiveCfg = new PassiveSkillConfig();
        passiveCfg.setPassiveSkillId(passiveSkillId);
        new PassiveSkillConfigService().addTriggerType(passiveCfg, PassiveSkillTriggerType.MOVE);
        battleSession.getCapabilityBundle().getPassiveSkillConfig().register(passiveCfg);

        GoodsBuyConfig firstGoodsCfg = new GoodsBuyConfig();
        firstGoodsCfg.skillId = 98211;
        firstGoodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        firstGoodsCfg.cpCost = 1;
        firstGoodsCfg.passiveSkillIds.add(passiveSkillId);
        unitCfg.registerGoodsBuyConfig(88211, firstGoodsCfg);

        GoodsBuyConfig secondGoodsCfg = new GoodsBuyConfig();
        secondGoodsCfg.skillId = 98212;
        secondGoodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        secondGoodsCfg.cpCost = 1;
        secondGoodsCfg.passiveSkillIds.add(passiveSkillId);
        unitCfg.registerGoodsBuyConfig(88212, secondGoodsCfg);

        PassiveSkillManager realPassiveManager = realSession.getPassiveSkillManager();
        when(battleSession.getPassiveSkillManager()).thenReturn(realPassiveManager);
        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 88211);
        commandCaptor.getValue().execute(battleSession);
        assertEquals(1, realPassiveManager.snapshotInstances().size());

        goodsHandler.handleBuyGoods(1L, 88212);
        commandCaptor.getAllValues().get(1).execute(battleSession);
        assertEquals(1, realPassiveManager.snapshotInstances().size(), "相同 passiveSkillId 的第二件物品不应重复挂载被动");

        goodsHandler.handleSellGoods(1L, 0);
        commandCaptor.getAllValues().get(2).execute(battleSession);
        realPassiveManager.tick(System.currentTimeMillis(), 0);
        assertEquals(1, realPassiveManager.snapshotInstances().size(), "仍有同被动物品在背包里时，不应提前卸载被动");
        assertTrue(new HeroService().getGoodsPassiveUniqueId(hero, passiveSkillId) > 0);

        goodsHandler.handleSellGoods(1L, 1);
        commandCaptor.getAllValues().get(3).execute(battleSession);
        realPassiveManager.tick(System.currentTimeMillis(), 0);
        assertEquals(0, realPassiveManager.snapshotInstances().size(), "最后一件离槽后才应卸载 goods passive");
        assertEquals(0L, new HeroService().getGoodsPassiveUniqueId(hero, passiveSkillId));
    }

    @Test
    @DisplayName("AskBuyGoods：应按补差价消耗旧件，并在免费上合成时插入父物品")
    void buyGoodsShouldConsumeComposeMaterialsAndUpgradeToParentGoods() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 3);
        new HeroGoodsSlotService().setGoodsSlot(hero, 1, 5101, 1);
        new HeroGoodsSlotService().setGoodsSlot(hero, 2, 5102, 1);

        GoodsBuyConfig childCfg = new GoodsBuyConfig();
        childCfg.skillId = 95101;
        childCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        childCfg.cpCost = 1;
        unitCfg.registerGoodsBuyConfig(5101, childCfg);

        GoodsBuyConfig brotherCfg = new GoodsBuyConfig();
        brotherCfg.skillId = 95102;
        brotherCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        brotherCfg.cpCost = 1;
        unitCfg.registerGoodsBuyConfig(5102, brotherCfg);

        GoodsBuyConfig originCfg = new GoodsBuyConfig();
        originCfg.skillId = 96101;
        originCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        originCfg.cpCost = 4;
        originCfg.downChild1Type = 5101;

        GoodsComposeUpConfig upCfg = new GoodsComposeUpConfig();
        upCfg.parentTypeId = 7101;
        upCfg.brotherTypeId = 5102;
        originCfg.upComposeList.add(upCfg);
        unitCfg.registerGoodsBuyConfig(6101, originCfg);

        GoodsBuyConfig parentCfg = new GoodsBuyConfig();
        parentCfg.skillId = 97101;
        parentCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        parentCfg.cpCost = 5;
        parentCfg.combineCpCost = 0;
        unitCfg.registerGoodsBuyConfig(7101, parentCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 6101);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(7101, new HeroService().getGoodsTypeIdAt(hero, 0));
        assertEquals(97101, new HeroService().getGoodsSkillIdAt(hero, 0));
        assertEquals(1, new HeroService().getGoodsCountAt(hero, 0));

        assertEquals(0, new HeroService().getGoodsCountAt(hero, 1));
        assertEquals(0, new HeroService().getGoodsCountAt(hero, 2));
        assertEquals(0, hero.getPersonalCp(), "应按补差价 3 点扣个人 CP");
        verify(battleSession).notifyCurCp(1001L, 0, 0);
        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskBuyGoods：唯一类型冲突时不应购买成功")
    void buyGoodsShouldRejectWhenUniqueTypeAlreadyOwned() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 5);
        new HeroGoodsSlotService().setGoodsSlot(hero, 0, 8201, 98201, 1);

        GoodsBuyConfig ownedCfg = new GoodsBuyConfig();
        ownedCfg.skillId = 98201;
        ownedCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        ownedCfg.cpCost = 1;
        ownedCfg.uniqueTypeId = 9;
        unitCfg.registerGoodsBuyConfig(8201, ownedCfg);

        GoodsBuyConfig buyCfg = new GoodsBuyConfig();
        buyCfg.skillId = 98202;
        buyCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        buyCfg.cpCost = 2;
        buyCfg.uniqueTypeId = 9;
        unitCfg.registerGoodsBuyConfig(8202, buyCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleBuyGoods(1L, 8202);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(8201, new HeroService().getGoodsTypeIdAt(hero, 0));
        assertEquals(98201, new HeroService().getGoodsSkillIdAt(hero, 0));
        assertEquals(1, new HeroService().getGoodsCountAt(hero, 0));

        assertEquals(5, hero.getPersonalCp(), "唯一类型冲突时不应扣 CP");
        verify(battleSession.getCapabilityBundle(), never()).notifyCurCp(1001L, 3, 0);
        verify(notifyService, never()).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle(), never()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskUseGoods：应在 battle command 执行时触发技能链路，避免外层异步竞态")
    void useGoodsShouldTriggerAttackWhenCommandExecutes() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new HeroGoodsSlotService().setGoodsSlot(hero, 2, 9901, 9001, 2);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleUseGoods(1L, 2);

        verify(battleCombatAppService, never())
            .attack(1L, 9001);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleCombatAppService).attack(1L,
            9001);

        assertEquals(1, new HeroService().getGoodsCountAt(hero, 2));
        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);

    }

    @Test
    @DisplayName("AskUseGoods：无限使用物品成功释放后不应扣减槽位")
    void useGoodsShouldKeepInfiniteUseItemAfterCommandExecutes() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new HeroGoodsSlotService().setGoodsSlot(hero, 2, 9902, 9002, 1, true,
            HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE);

        new HeroService().setGoodsStateAt(hero, 2, SkillState.USING.getValue(), 1234L);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleUseGoods(1L, 2);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleCombatAppService).attack(1L,
            9002);

        assertEquals(1, new HeroService().getGoodsCountAt(hero, 2));
        assertEquals(HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE, new HeroService().getGoodsSpecialFlagAt(hero, 2));
        assertFalse(new HeroService().isGoodsComposedAt(hero, 2));
        assertEquals(HeroConsts.GOODS_STATE_FREE, new HeroService().getGoodsStateAt(hero, 2));
        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskUseGoods：InvalidButNotDestory 物品不应走普通使用链")
    void useGoodsShouldRejectInvalidButNotDestroyItem() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new HeroGoodsSlotService().setGoodsSlot(hero, 2, 9903, 9003, 1, false,
            HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleUseGoods(1L, 2);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleCombatAppService, never())
            .attack(1L, 9003);

        assertEquals(1, new HeroService().getGoodsCountAt(hero, 2));
        assertEquals(HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY,
            new HeroService().getGoodsSpecialFlagAt(hero, 2));
        verify(notifyService, never()).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle(), never()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskSellGoods：应返还一半 CP 并同步物品与英雄信息")
    void sellGoodsShouldRefundHalfCpAndNotify() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 1);
        new HeroGoodsSlotService().setGoodsSlot(hero, 3, 9931, 9301, 2, true);
        new HeroService().setGoodsStateAt(hero, 3, SkillState.USING.getValue(), System.currentTimeMillis());

        GoodsBuyConfig goodsCfg = new GoodsBuyConfig();
        goodsCfg.skillId = 9301;
        goodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 5;
        unitCfg.registerGoodsBuyConfig(9931, goodsCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleSellGoods(1L, 3);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(1, new HeroService().getGoodsCountAt(hero, 3));
        assertEquals(3, hero.getPersonalCp(), "应返还原价一半的个人 CP");
        assertFalse(new HeroService().isGoodsComposedAt(hero, 3), "卖出后保留的同槽物品不应继续带 composed 展示态");
        assertEquals(HeroConsts.GOODS_STATE_FREE, new HeroService().getGoodsStateAt(hero, 3));
        verify(battleSession).notifyCurCp(1001L, 3, 0);
        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskMoveGoods：应交换整段物品运行态而不是重置展示字段")
    void moveGoodsShouldSwapFullGoodsRuntime() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new HeroGoodsSlotService().setGoodsSlot(hero, 1, 9941, 9401, 1, true,
            HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE);
        new HeroService().setGoodsStateAt(hero, 1, SkillState.USING.getValue(), 1111L);
        new HeroGoodsSlotService().setGoodsSlot(hero, 4, 9942, 9402, 2);
        new HeroService().setGoodsStateAt(hero, 4, SkillState.RELEASING.getValue(), 2222L);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        goodsHandler.handleMoveGoods(1L, 1, 4);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(9942, new HeroService().getGoodsTypeIdAt(hero, 1));
        assertEquals(9402, new HeroService().getGoodsSkillIdAt(hero, 1));
        assertEquals(2, new HeroService().getGoodsCountAt(hero, 1));
        assertFalse(new HeroService().isGoodsComposedAt(hero, 1));
        assertEquals(SkillState.RELEASING.getValue(), new HeroService().getGoodsStateAt(hero, 1));
        assertEquals(2222L, new HeroService().getGoodsStateBeginTimeMillisAt(hero, 1));

        assertEquals(9941, new HeroService().getGoodsTypeIdAt(hero, 4));
        assertEquals(9401, new HeroService().getGoodsSkillIdAt(hero, 4));
        assertEquals(1, new HeroService().getGoodsCountAt(hero, 4));
        assertTrue(new HeroService().isGoodsComposedAt(hero, 4));
        assertEquals(HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE, new HeroService().getGoodsSpecialFlagAt(hero, 4));
        assertEquals(SkillState.USING.getValue(), new HeroService().getGoodsStateAt(hero, 4));
        assertEquals(1111L, new HeroService().getGoodsStateBeginTimeMillisAt(hero, 4));

        verify(notifyService).notifyGoodsInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle(), never()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskAbsorbMonster：应扣真实 CP、写吸附技能并消费锁定野怪")
    void absorbMonsterShouldConsumeLockedMonster() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        new GameUnitWriteDao().setPersonalCp(hero, 5);
        NPC monster = new NPC(2001L, 33001, "M", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 5, 3) {
            // 匿名内部类
        };

        UnitConfig npcCfg = new UnitConfig();
        npcCfg.absorbConsumeCp = 3;
        npcCfg.absorbSkillId = 93001;
        unitCfg.registerNpcConfig(33001, npcCfg);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);
        when(battleSession.getLockedTarget(1L)).thenReturn(2001L);
        when(battleSession.getCapabilityBundle().getUnit(2001L)).thenReturn(monster);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        specialActionHandler.handleAbsorbMonster(1L, 1);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(33001, new HeroService().getAbsorbMonsterTypeId(hero, 1));
        assertEquals(93001, new HeroService().getAbsorbSkillId(hero, 1));
        assertEquals(2, hero.getPersonalCp());
        verify(battleSession.getCapabilityBundle()).unregisterUnit(2001L, "ask-absorb-monster");
        verify(battleSession).notifyCurCp(1001L, 2, 0);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskGasExplosion：满 Fury 时应进入怒气运行态并清空代理值")
    void gasExplosionShouldEnterFuryRunStateWhenFuryFull() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 100);
        hero.setCurrentMana(100);
        new GameUnitWriteDao().setSkillSyncState(hero, SkillState.USING, 99001, 2001L);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        specialActionHandler.handleGasExplosion(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(100, hero.getCurrentMana(), "独立 Fury runtime 不应再误消费 MP");
        assertEquals(0, new HeroService().getCurrentFuryValue(hero));
        assertEquals(HeroConsts.FURY_STATE_RUN, new HeroService().getFuryState(hero));
        assertEquals(SkillState.FREE, hero.getSkillSyncState());
        assertEquals(true, new HeroService().isFuryRunState(hero));
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("Hero Fury：18 秒运行态结束后应回到 NullState 并清空 FuryValue")
    void furyRunStateShouldTimeoutAfter18Seconds() {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 100);
        new HeroService().setCurrentFuryValue(hero, 100);

        long start = 10_000L;
        assertEquals(true, new GameUnitQueryService().getBehaviorAccess(hero).tryEnterFuryRunState(hero, start));
        assertEquals(false, new GameUnitQueryService().getBehaviorAccess(hero)
            .checkFuryRunTimeout(hero, start + HeroConsts.FURY_RUN_DURATION_MS - 1));
        assertEquals(true, new HeroService().isFuryRunState(hero));

        assertEquals(true, new GameUnitQueryService().getBehaviorAccess(hero)
            .checkFuryRunTimeout(hero, start + HeroConsts.FURY_RUN_DURATION_MS));
        assertEquals(0, new HeroService().getCurrentFuryValue(hero));
        assertEquals(HeroConsts.FURY_STATE_NULL, new HeroService().getFuryState(hero));
        assertEquals(false, new HeroService().isFuryRunState(hero));
    }

    @Test
    @DisplayName("Hero Fury：入场重置应清空 FuryValue/State")
    void resetFuryOnEnterBattleShouldClearFuryValueAndState() {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 100);
        new HeroService().setCurrentFuryValue(hero, 100);
        new HeroService().setFuryRunState(hero, true);
        new GameUnitWriteDao().setSkillSyncState(hero, SkillState.USING, 99001, 2001L);

        new GameUnitQueryService().getBehaviorAccess(hero).resetFuryOnEnterBattle(hero);

        assertEquals(0, new HeroService().getCurrentFuryValue(hero));
        assertEquals(HeroConsts.FURY_STATE_NULL, new HeroService().getFuryState(hero));
        assertEquals(false, new HeroService().isFuryRunState(hero));
        assertEquals(SkillState.FREE, hero.getSkillSyncState());
    }

    @Test
    @DisplayName("AskGasExplosion：Fury 未满时不应进入怒气运行态")
    void gasExplosionShouldIgnoreWhenFuryNotFull() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 100);
        hero.setCurrentMana(40);
        new GameUnitWriteDao().setSkillSyncState(hero, SkillState.USING, 99001, 2001L);

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        unitTable.register(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        specialActionHandler.handleGasExplosion(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(40, hero.getCurrentMana());
        assertEquals(SkillState.USING, hero.getSkillSyncState());
        assertEquals(false, new HeroService().isFuryRunState(hero));
        verify(battleSession.getCapabilityBundle(), never()).notifyFuryStateChanged(1001L);
        verify(notifyService, never()).notifyFuryValueChanged(1001L);
        verify(battleSession.getCapabilityBundle(), never()).notifySkillInfoChanged(1001L);
        verify(battleSession.getCapabilityBundle(), never()).notifyHeroInfoChanged(1001L);

    }

}
