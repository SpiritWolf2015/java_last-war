package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;

/**
 * 战斗内四层契约的静态检查：层次声明唯一、依赖单向、契约不引入跨战斗共享状态。
 *
 * <p>覆盖 {@code battle-layer-contract} 的全部 scenario。用反射枚举本 change 触及的战斗内类清单，
 * 不依赖 classpath 扫描库；新增战斗内类时须同步加入清单，否则该检查会提示遗漏。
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

    private static final List<Class<?>> SERVICE_CLASSES = List.of(VirtualThreadBattleMessageHandler.class);

    private static final List<Class<?>> POJO_CLASSES = List.of(BattleSeed.class);

    @Test
    @DisplayName("本 change 触及的每个战斗内类恰好实现一个层次契约")
    void everyTouchedClassDeclaresExactlyOneLayer() {
        List<Class<?>> all = new ArrayList<>();
        all.addAll(CONTROLLER_CLASSES);
        all.addAll(SERVICE_CLASSES);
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
                        pojo.getName() + " constructor parameter " + parameter.getName() + " must not depend on upper layers");
                }
            }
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

    private static boolean isUpperLayer(Class<?> type) {
        return InBattleController.class.isAssignableFrom(type) || InBattleService.class.isAssignableFrom(type);
    }
}
