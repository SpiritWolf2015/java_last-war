package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattlePathCacheService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAbsorbMonsterMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAutoAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyRebornHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskEnterBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGasExplosionMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGuideStepCompMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskLockTargetMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveDirMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMovePosMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskQuickBattleEndMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectRunePageMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSellGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskStopMoveMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskTrySelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseSkillMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.GuideStepCompGuideMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportAltarStrawSolderMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportLoadBattleCompleteMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsManager;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsUseSystem;
import com.gzc.just.play.last.war.sceneserver.move.MoveManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.MapFileNavMapLoader;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.sight.object.BuffSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.GameUnitSightAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.PassiveSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.VirtualSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter;

/**
 * 战斗内四层契约的静态检查：层次声明唯一、依赖单向、契约不引入跨战斗共享状态。
 *
 * <p>覆盖 {@code battle-layer-contract} 与 {@code battle-layer-dao-service-declaration} 的
 * 全部 scenario。用反射枚举本 change 触及的战斗内类清单，不依赖 classpath 扫描库；
 * 新增战斗内类时须同步加入清单，否则该检查会提示遗漏。
 */
@DisplayName("战斗内四层契约：层次声明与单向依赖静态检查")
class BattleLayerContractTest {

    private static final List<Class<?>> CONTRACTS = List.of(
        InBattleController.class, InBattleService.class, InBattleDao.class, InBattlePojo.class);

    private static final List<Class<?>> CONTROLLER_CLASSES = List.of(
        BattleMessageRouter.class, BattleMessageOutbound.class,
        AskAbsorbMonsterMessageHandler.class, AskAttackMessageHandler.class,
        AskAutoAttackMessageHandler.class, AskBuyGoodsMessageHandler.class,
        AskBuyRebornHeroMessageHandler.class, AskEnterBattleMessageHandler.class,
        AskGasExplosionMessageHandler.class, AskGuideStepCompMessageHandler.class,
        AskLockTargetMessageHandler.class, AskMoveDirMessageHandler.class,
        AskMoveGoodsMessageHandler.class, AskMovePosMessageHandler.class,
        AskQuickBattleEndMessageHandler.class, AskSelectHeroMessageHandler.class,
        AskSelectRunePageMessageHandler.class, AskSellGoodsMessageHandler.class,
        AskStopMoveMessageHandler.class, AskTrySelectHeroMessageHandler.class,
        AskUseGoodsMessageHandler.class, AskUseSkillMessageHandler.class,
        GuideStepCompGuideMessageHandler.class, ReportAltarStrawSolderMessageHandler.class,
        ReportLoadBattleCompleteMessageHandler.class);

    private static final List<Class<?>> SERVICE_CLASSES = List.of(
        VirtualThreadBattleMessageHandler.class,
        BattleSpecialActionAppService.class, BattleCombatAppService.class,
        BattleUnitCombatService.class,
        BattleEffectChainService.class, BattleEntryAppService.class,
        BattleFinishRulesService.class, BattleGoodsRuleService.class, BattleGoodsService.class,
        BattleMovementAppService.class, BattlePathCacheService.class,
        MoveRejectStateSyncService.class, NavigationService.class,
        BattlePhaseAppService.class, BattleRecoveryAppService.class,
        BattleService.class, BattleSyncAllBattleInfoService.class, BattleSpaceService.class,
        ActionStateSyncSystem.class, BattleEffectTickSystem.class, BattleGuideEventService.class,
        BattleHurtRuleService.class, BattleNotifyService.class, BattlePassiveTickSystem.class,
        BattleRobotAiTickSystem.class, BattleSightTickSystem.class, BattleSpawnSystem.class,
        BattleUnitEventBridgeService.class, BattleUnitTickSystem.class, BattleUnitBehaviorService.class,
        MovementSyncSystem.class,
        RobotAiSystem.class, SightSystem.class, SkillStateSyncSystem.class,
        TargetSelectionService.class, BattlePlayerMembershipService.class,
        BattlePlayerRuntimeService.class, BattleWorldLifecycleService.class,
        SightNotifyService.class, CssSightMgr.class, CssSightSourceAdapter.class,
        BuffSightObject.class, GameUnitSightAdapter.class, LinkSightObject.class,
        PassiveSightObject.class, RangeSightObject.class, VirtualSightObject.class,
        AStarPathFinder.class, MapFileNavMapLoader.class, NavMapManager.class,
        BattleUnitFactory.class, GoodsUseSystem.class, MoveManager.class);

    private static final List<Class<?>> DAO_CLASSES = List.of(
        UnitRegistry.class, PlayerRegistry.class, CssSight.class, DefaultSightRegistryCenter.class,
        GridNavMap.class, GoodsManager.class);

    private static final List<Class<?>> POJO_CLASSES = List.of(
        BattleSeed.class, BattleUserInfo.class, BattleInfo.class,
        GameObject.class, GameUnit.class, Hero.class, NPC.class,
        SightMsgType.class, SightType.class);

    /**
     * D1 允许保留在 pojo 的登记方法：状态刷新原语、事件通知原语、只读值查询、
     * 监听器集合原语与基于自身字段的纯值计算 helper。
     *
     * <p>按类显式登记，依据 design D1 / D8 / D11；未登记方法仍按前缀白名单判定，
     * 故新增业务方法若未先迁移就会被 pojoClassesHaveNoBusinessMethods 拦下。
     * 本名单 SHALL NOT 用于放行控制流 / 跨对象协作 / 时间 / IO / 状态变更业务方法。
     */
    private static final Map<Class<?>, Set<String>> D1_ALLOWED_METHODS = Map.of(
        GameUnit.class, Set.of(
            // D1 纯值计算：private static，无实例状态可改
            "sanitizeOffset", "applyPositionOffset", "classifyHurtSourceType", "normalizePermille",
            // D1 / D8 只读值查询：基于自身字段、不修改状态、不跨对象协作
            "ifCanImpact", "sumDamageTakenForRobotAi",
            // D11 状态刷新原语：按传入时间刷新自身字段，被 getter 与 combat service 共用
            "updateShieldState",
            // 监听器集合原语：等价于集合字段的 add 访问器
            "addListener",
            // 事件通知原语：单行监听器转发，由 battle/combat 与 battle/move 的 service 调用
            "notifyDamageTaken", "notifyHealthRestored", "notifyManaRestored",
            "notifyDead", "notifyRevived", "notifyMoved", "notifyKillAchieved"),
        Hero.class, Set.of(
            // D1 纯值计算：道具特殊位 / 数量 / 狂暴状态的归一化
            "normalizeGoodsSpecialFlag", "normalizeGoodsCount", "normalizeFuryState"),
        BattleInfo.class, Set.of(
            // 容器 add 原语：等价于 playerInfos 字段的 put 访问器
            "addBattleUser"));

    @Test
    @DisplayName("本 change 触及的每个战斗内类恰好实现一个层次契约")
    void everyTouchedClassDeclaresExactlyOneLayer() {
        List<Class<?>> all = new ArrayList<>();
        all.addAll(CONTROLLER_CLASSES);
        all.addAll(SERVICE_CLASSES);
        all.addAll(DAO_CLASSES);
        all.addAll(POJO_CLASSES);
        for (Class<?> cls : all) {
            long declared = CONTRACTS.stream().filter(contract -> contract.isAssignableFrom(cls)).count();
            assertEquals(1, declared, cls.getName() + " must declare exactly one layer contract");
        }
    }

    @Test
    @DisplayName("消息入口类只声明 controller 层")
    void controllerClassesDeclareOnlyController() {
        for (Class<?> cls : CONTROLLER_CLASSES) {
            assertTrue(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("service 层类只声明 InBattleService")
    void serviceClassesDeclareOnlyService() {
        for (Class<?> cls : SERVICE_CLASSES) {
            assertTrue(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("dao 层类只声明 InBattleDao")
    void daoClassesDeclareOnlyDao() {
        for (Class<?> cls : DAO_CLASSES) {
            assertTrue(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("契约接口仍为空标记接口，无字段、无静态方法（不构成全局反查入口）")
    void contractsAreEmptyMarkersWithoutGlobalLookup() {
        for (Class<?> contract : CONTRACTS) {
            assertTrue(contract.isInterface(), contract.getName());
            assertEquals(0, contract.getDeclaredMethods().length, contract.getName());
            assertEquals(0, contract.getDeclaredFields().length, contract.getName());
        }
        assertTrue(BattleMessageHandler.class.isInterface());
        assertEquals(1, BattleMessageHandler.class.getInterfaces().length);
        assertEquals(InBattleController.class, BattleMessageHandler.class.getInterfaces()[0]);
    }

    @Test
    @DisplayName("pojo 层不反向依赖 controller / service 层")
    void pojoDoesNotDependOnUpperLayers() {
        for (Class<?> pojo : POJO_CLASSES) {
            for (Field field : pojo.getDeclaredFields()) {
                assertFalse(isUpperLayer(field.getType()),
                    pojo.getName() + " field " + field.getName() + " must not depend on upper layers");
            }
            for (Constructor<?> constructor : pojo.getDeclaredConstructors()) {
                for (Class<?> parameter : constructor.getParameterTypes()) {
                    assertFalse(isUpperLayer(parameter),
                        pojo.getName() + " constructor parameter " + parameter.getName()
                            + " must not depend on upper layers");
                }
            }
        }
    }

    @Test
    @DisplayName("service 层不反向依赖 controller 层")
    void serviceDoesNotDependOnController() {
        for (Class<?> cls : SERVICE_CLASSES) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class));
        }
    }

    @Test
    @DisplayName("dao 层不反向依赖 controller / service 层")
    void daoDoesNotDependOnUpperLayers() {
        for (Class<?> cls : DAO_CLASSES) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class, InBattleService.class));
        }
    }

    @Test
    @DisplayName("controller 层不直接持有战斗状态容器；service 层不含 playerId 反查依赖")
    void upperLayersDoNotBypassServiceBoundary() {
        for (Class<?> controller : CONTROLLER_CLASSES) {
            for (Field field : controller.getDeclaredFields()) {
                assertFalse(field.getType() == UnitRegistry.class || field.getType() == BattleSession.class,
                    controller.getName() + " field " + field.getName() + " must not hold a battle state container");
            }
        }
        for (Field field : VirtualThreadBattleMessageHandler.class.getDeclaredFields()) {
            assertFalse(field.getType() == EnhancedBattleSessionManager.class,
                "service must not resolve battle sessions by playerId");
        }
    }

    @Test
    @DisplayName("两场战斗的 pojo 实例状态互不影响")
    void twoBattlesHaveIsolatedPojoState() {
        BattleSeed first = new BattleSeed(101L, "Battle-A", 112L, BattleInfo.BattleType.MATCH, null, null);
        BattleSeed second = new BattleSeed(202L, "Battle-B", 112L, BattleInfo.BattleType.GUIDE1, null, null);
        assertEquals(101L, first.getBattleId());
        assertEquals(202L, second.getBattleId());
        assertFalse(first.getBattleType() == second.getBattleType());
    }

    /** 检查类的字段、构造参数与方法签名，确保不引用上层契约的实现类型。 */
    private static void assertNoUpperLayerTypes(Class<?> cls, List<Class<?>> upperLayers) {
        for (Field field : cls.getDeclaredFields()) {
            assertNoUpperLayerType(cls, "field " + field.getName(), field.getType(), upperLayers);
        }
        for (Constructor<?> constructor : cls.getDeclaredConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            for (int i = 0; i < parameters.length; i++) {
                assertNoUpperLayerType(cls, "ctor param " + i, parameters[i], upperLayers);
            }
        }
        for (Method method : cls.getDeclaredMethods()) {
            assertNoUpperLayerType(cls, "method " + method.getName() + " return",
                method.getReturnType(), upperLayers);
            Class<?>[] parameters = method.getParameterTypes();
            for (int i = 0; i < parameters.length; i++) {
                assertNoUpperLayerType(cls, "method " + method.getName() + " param " + i,
                    parameters[i], upperLayers);
            }
        }
    }

    /** 断言单个类型不属于任一上层契约。 */
    private static void assertNoUpperLayerType(Class<?> cls, String where, Class<?> type,
        List<Class<?>> upperLayers) {
        for (Class<?> upper : upperLayers) {
            assertFalse(upper.isAssignableFrom(type),
                cls.getName() + " " + where + " (" + type.getName() + ") must not depend on "
                    + upper.getSimpleName());
        }
    }

    @Test
    @DisplayName("pojo 层实现类不承载业务逻辑")
    void pojoClassesHaveNoBusinessMethods() {
        for (Class<?> pojo : POJO_CLASSES) {
            for (Method method : pojo.getDeclaredMethods()) {
                if (method.isSynthetic()) {
                    continue;
                }
                assertTrue(isAccessorOrValueQuery(method),
                    pojo.getName() + "." + method.getName() + " must be a plain accessor in a pojo");
            }
        }
    }

    @Test
    @DisplayName("D1 登记原语在对应类确有声明，且不与前缀白名单重复")
    void d1AllowedMethodsAreDeclaredAndNonRedundant() {
        assertFalse(D1_ALLOWED_METHODS.isEmpty(), "D1 登记名单不应为空");
        for (Map.Entry<Class<?>, Set<String>> entry : D1_ALLOWED_METHODS.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                assertTrue(declared.contains(name),
                    entry.getKey().getSimpleName() + "." + name + " 未在类中声明，登记项已失效");
                assertFalse(name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
                    || name.startsWith("has") || name.startsWith("can"),
                    entry.getKey().getSimpleName() + "." + name + " 已被前缀白名单覆盖，登记冗余");
            }
        }
    }

    /** 判定方法是否为 pojo 允许的访问器、只读值查询或 D1 登记原语。 */
    private static boolean isAccessorOrValueQuery(Method method) {
        String name = method.getName();
        if (D1_ALLOWED_METHODS.getOrDefault(method.getDeclaringClass(), Set.of()).contains(name)) {
            return true;
        }
        // 枚举由编译器生成的 values()/valueOf() 非 synthetic，属语言结构而非业务逻辑
        if (method.getDeclaringClass().isEnum() && (name.equals("values") || name.equals("valueOf"))) {
            return true;
        }
        return name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
            || name.startsWith("has") || name.startsWith("can") || name.equals("equals")
            || name.equals("hashCode") || name.equals("toString");
    }

    private static boolean isUpperLayer(Class<?> type) {
        return InBattleController.class.isAssignableFrom(type) || InBattleService.class.isAssignableFrom(type);
    }
}
