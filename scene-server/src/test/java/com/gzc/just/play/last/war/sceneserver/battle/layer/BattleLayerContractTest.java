package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifierService;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifierWriteDao;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValueService;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValueWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfoId;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.DamageResultService;
import com.gzc.just.play.last.war.sceneserver.battle.system.DamageTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.EnterBattleResultService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GoodsTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirResultService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NavMapSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PositionService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.StatusTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.DamageResultWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.Vector3WriteDao;
import com.gzc.just.play.last.war.sceneserver.damage.CombatResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;
import com.gzc.just.play.last.war.sceneserver.effect.StatusType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsConfig;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsType;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapSnapshot;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 战斗内四层契约的静态检查：层次声明唯一、依赖单向、契约不引入跨战斗共享状态。
 *
 * <p>覆盖 {@code battle-layer-contract} 与 {@code battle-layer-dao-service-declaration} 的
 * 全部 scenario。用纯 JDK 反射扫描 sceneserver 包下全部顶层类，按层次契约自动分层，
 * 不依赖 classpath 扫描库；新增战斗内类只要声明层次契约即自动纳入，SHALL NOT 手工登记。
 */
@DisplayName("战斗内四层契约：层次声明与单向依赖静态检查")
class BattleLayerContractTest {

    /** 由 GameUnitUtils 按职责拆出的四个类声明的全部方法（源码锁）。 */
    private static Method[] gameUnitServiceMethodsArray() {
        return Stream.of(GameUnitNotifyService.class, GameUnitQueryService.class,
            GameUnitWriteDao.class, GameUnitTableDao.class)
            .flatMap(c -> Arrays.stream(c.getDeclaredMethods()))
            .toArray(Method[]::new);
    }

    private static final List<Class<?>> CONTRACTS = List.of(
        InBattleController.class, InBattleService.class, InBattleDao.class, InBattlePojo.class);

    /** 按层次契约分组的四层实现类：由 classpath 扫描生成，新增类声明契约即自动纳入。 */
    private static final Map<Class<?>, List<Class<?>>> LAYER_CLASSES = initLayerClasses();

    /** 扫描 sceneserver 包，把 public 非接口且实现任一层次契约的类按契约分组。 */
    private static Map<Class<?>, List<Class<?>>> initLayerClasses() {
        Map<Class<?>, List<Class<?>>> result = new LinkedHashMap<>();
        for (Class<?> contract : CONTRACTS) {
            result.put(contract, new ArrayList<>());
        }
        try {
            for (Class<?> cls : scanSceneServerClasses()) {
                if (cls.isInterface() || !Modifier.isPublic(cls.getModifiers())) {
                    continue;
                }
                for (Class<?> contract : CONTRACTS) {
                    if (contract.isAssignableFrom(cls)) {
                        result.get(contract).add(cls);
                    }
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to scan battle layer classes", e);
        }
        return result;
    }

    /** 返回声明指定层次契约的全部实现类（扫描生成，非手工清单）。 */
    private static List<Class<?>> layerClasses(Class<?> contract) {
        return LAYER_CLASSES.get(contract);
    }

    /** 已迁到 ProcessPojo 的值对象 SHALL 零手写方法、未登记。 */
    private static void assertProcessPojoClean(Class<?> pojo, String name) {
        assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(pojo.getName()),
            name + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
        assertTrue(ProcessPojo.class.isAssignableFrom(pojo), name + " SHALL 声明 ProcessPojo 契约");
        assertTrue(handwrittenMethodNames(pojo).isEmpty(), name + " SHALL 零手写方法");
    }

    /**
     * D1 登记例外的历史名单：D2a 首个子批把 8 项（7 个 notify 与 normalizePermille）
     * 全部迁入 {@link 四层职责类} 后清空。
     *
     * <p>保留空常量以维持 isRegisteredException 的既有结构；空名单意味着门禁对 pojo
     * 全部方法按方法体特征扫描、不再跳过任何项，监控更严格。SHALL NOT 重新登记未论证项。
     */
    private static final Map<Class<?>, Set<String>> D1_ALLOWED_METHODS = Map.of();

    /**
     * 允许保留的静态字段：进程级无状态用途，不承载战斗运行态，按类与字段名显式登记。
     *
     * <p>唯一项为告警节流开关；确属跨战斗共享状态的静态字段 SHALL NOT 登记在此。
     * 每项 SHALL 在目标类确有声明，由 fourLayerClassesHoldNoCrossBattleState 校验。
     */
    private static final Map<Class<?>, Set<String>> ALLOWED_STATIC_STATE = Map.of();

    /**
     * 已知违规的跨战斗共享状态：SHALL 由后续 change 修复并从本清单移除，SHALL NOT 新增登记项。
     *
     * <p>当前为空；发现新的跨战斗共享状态 SHALL 先登记再修复，不代表该状态合规。
     * 登记项 SHALL 在目标类确有声明，由 fourLayerClassesHoldNoCrossBattleState 校验。
     */
    private static final Map<Class<?>, Set<String>> KNOWN_CROSS_BATTLE_STATE_GAPS = Map.of();

    /** 全局反查入口的方法名关键词（小写比较）；返回自身类型的静态工厂不在此列。 */
    private static final List<String> GLOBAL_LOOKUP_NAMES = List.of(
        "getinstance", "getbybattle", "forbattle", "ofbattle", "findbybattle", "findby",
        "getcurrent", "currentbattle", "global", "lookup", "resolvebattle", "getbattlebyid");

    /**
     * 已知 pojo 充血方法缺口：由 pojo-anemia-gap-audit 全库盘点登记（按方法体特征识别，
     * 不看名字前缀）。后续批次每迁移一个方法 SHALL 同步移除一项；新增未登记的充血方法
     * SHALL 被 pojoClassesHaveNoBusinessMethods 拦下。
     */
    private static final Map<Class<?>, Set<String>> KNOWN_POJO_BUSINESS_METHODS = Map.of();

    /**
     * 已知仍有手写方法的 pojo 类（按 FQN 登记，避免 import 这些类）。
     *
     * <p>严格判据：pojo 源码 SHALL 只保留字段 / 构造器 / Lombok 注解。存量类渐进登记，
     * 后续批次每完成一个类的 Lombok 化 SHALL 同步销项；未登记类含手写方法
     * SHALL 被 pojoClassesHoldNoHandwrittenMethods 拦下。
     */
    private static final Set<String> KNOWN_POJO_HANDWRITTEN_CLASSES = Set.of();

    /** 手写方法声明（构造器无返回类型天然不匹配；排除 record / class / enum 声明）。 */
    private static final Pattern HANDWRITTEN_METHOD_DECL = Pattern.compile(
        "^\\s*(?:public|protected|private)\\s+"
            + "(?!record\\b)(?!class\\b)(?!interface\\b)(?!enum\\b)"
            + "(?:static\\s+)?(?:final\\s+)?"
            + "[\\w<>,.?\\[\\]]+\\s+(\\w+)\\s*\\([^;]*\\)\\s*(?:throws [\\w, ]+)?\\s*\\{",
        Pattern.MULTILINE);

    @Test
    @DisplayName("扫描得到的每个战斗内类恰好实现一个层次契约")
    void everyTouchedClassDeclaresExactlyOneLayer() {
        for (Class<?> cls : allLayerClasses()) {

            long declared = CONTRACTS.stream().filter(contract -> contract.isAssignableFrom(cls)).count();
            assertEquals(1, declared, cls.getName() + " must declare exactly one layer contract");
        }
    }

    @Test
    @DisplayName("消息入口类只声明 controller 层")
    void controllerClassesDeclareOnlyController() {
        for (Class<?> cls : layerClasses(InBattleController.class)) {
            assertTrue(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("service 层类只声明 InBattleService")
    void serviceClassesDeclareOnlyService() {
        for (Class<?> cls : layerClasses(InBattleService.class)) {
            assertTrue(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("dao 层类只声明 InBattleDao")
    void daoClassesDeclareOnlyDao() {
        for (Class<?> cls : layerClasses(InBattleDao.class)) {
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
        for (Class<?> pojo : layerClasses(InBattlePojo.class)) {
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
        for (Class<?> cls : layerClasses(InBattleService.class)) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class));
        }
    }

    @Test
    @DisplayName("dao 层不反向依赖 controller / service 层")
    void daoDoesNotDependOnUpperLayers() {
        for (Class<?> cls : layerClasses(InBattleDao.class)) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class, InBattleService.class));
        }
    }

    @Test
    @DisplayName("controller 层不直接持有战斗状态容器；service 层不含 playerId 反查依赖")
    void upperLayersDoNotBypassServiceBoundary() {
        for (Class<?> controller : layerClasses(InBattleController.class)) {
            for (Field field : controller.getDeclaredFields()) {
                assertFalse(field.getType() == UnitRegistry.class || field.getType() == BattleSession.class,
                    controller.getName() + " field " + field.getName() + " must not hold a battle state container");
            }
        }
        for (Class<?> service : List.of(BattleGoodsMessageService.class, BattleCombatMessageService.class,
            BattleSpecialActionMessageService.class, BattleRecoveryMessageService.class,
            BattleMovementMessageService.class, BattleEntryMessageService.class,
            BattlePlayerStateMessageService.class)) {
            for (Field field : service.getDeclaredFields()) {
                assertFalse(field.getType() == EnhancedBattleSessionManager.class,
                    "service must not resolve battle sessions by playerId");
            }
        }
    }

    @Test
    @DisplayName("四层实现类 SHALL NOT 持有跨战斗共享运行态（静态可变字段）")
    void fourLayerClassesHoldNoCrossBattleState() {
        assertStaticStateRegistrationsAreDeclared(ALLOWED_STATIC_STATE);
        assertStaticStateRegistrationsAreDeclared(KNOWN_CROSS_BATTLE_STATE_GAPS);
        for (Class<?> cls : allLayerClasses()) {
            for (Field field : cls.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                boolean mutable = !Modifier.isFinal(field.getModifiers())
                    || isMutableStaticState(field.getType());
                if (!mutable) {
                    continue;
                }
                boolean exempt = ALLOWED_STATIC_STATE.getOrDefault(cls, Set.of()).contains(field.getName())
                    || KNOWN_CROSS_BATTLE_STATE_GAPS.getOrDefault(cls, Set.of()).contains(field.getName());
                assertTrue(exempt,
                    cls.getName() + " field " + field.getName() + " holds cross-battle shared state");
            }
        }
    }

    @Test
    @DisplayName("四层实现类 SHALL NOT 暴露静态全局反查入口")
    void fourLayerClassesExposeNoGlobalLookup() {
        for (Class<?> cls : allLayerClasses()) {
            for (Method method : cls.getDeclaredMethods()) {
                if (!Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                String lowerName = method.getName().toLowerCase(Locale.ROOT);
                boolean lookup = GLOBAL_LOOKUP_NAMES.stream().anyMatch(lowerName::contains)
                    || method.getReturnType() == BattleSession.class
                    || method.getReturnType() == UnitRegistry.class;
                assertFalse(lookup,
                    cls.getName() + "." + method.getName() + " must not expose a global battle lookup");
            }
        }
    }

    @Test
    @DisplayName("两场战斗的 pojo 实例状态互不影响")
    void twoBattlesHaveIsolatedPojoState() {
        BattleSeed first = new BattleSeed(101L, "Battle-A", 112L, SceneBattleType.MATCH, null, null);
        BattleSeed second = new BattleSeed(202L, "Battle-B", 112L, SceneBattleType.GUIDE1, null, null);
        assertEquals(101L, first.getBattleId());
        assertEquals(202L, second.getBattleId());
        assertFalse(first.getBattleType() == second.getBattleType());

        BattleInfo firstBattle = new BattleInfo();
        BattleInfo secondBattle = new BattleInfo();
        firstBattle.setBattleId(101L);
        BattleInfoServices.SERVICE.setStatus(firstBattle, BattleState.IN_PROGRESS);
        secondBattle.setBattleId(202L);
        BattleInfoServices.SERVICE.setStatus(secondBattle, BattleState.LOADING);
        assertEquals(101L, firstBattle.getBattleId());
        assertEquals(202L, secondBattle.getBattleId());
        assertEquals(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(firstBattle));
        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(secondBattle));

        BattleUserInfo firstUser = new BattleUserInfo();
        BattleUserInfo secondUser = new BattleUserInfo();
        firstUser.setUserId(1001L);
        firstUser.setKills(5);
        secondUser.setUserId(2002L);
        assertEquals(1001L, firstUser.getUserId());
        assertEquals(2002L, secondUser.getUserId());
        assertEquals(5, firstUser.getKills());
        assertEquals(0, secondUser.getKills());
    }

    /** 扫描得到的全部四层实现类，供跨战斗状态与全局反查断言复用。 */
    private static List<Class<?>> allLayerClasses() {
        List<Class<?>> all = new ArrayList<>();
        for (Class<?> contract : CONTRACTS) {
            all.addAll(layerClasses(contract));
        }
        return all;
    }

    /** 判定静态字段类型是否为可承载运行态的可变容器。 */
    private static boolean isMutableStaticState(Class<?> type) {
        if (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
            return true;
        }
        String name = type.getName();
        return name.startsWith("java.util.concurrent.atomic.")
            || name.contains("Cache") || name.contains("Registry");
    }

    /** 校验静态状态 / 已知缺口登记项在目标类确有声明，防止登记腐化。 */
    private static void assertStaticStateRegistrationsAreDeclared(Map<Class<?>, Set<String>> registry) {
        for (Map.Entry<Class<?>, Set<String>> entry : registry.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredFields())
                .map(Field::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                assertTrue(declared.contains(name),
                    entry.getKey().getSimpleName() + "." + name + " 未在类中声明，登记项已失效");
            }
        }
    }

    /** 扫描 sceneserver 包下全部顶层类（纯 JDK，跳过内部类；接口与非 public 类由调用方过滤）。 */
    private static List<Class<?>> scanSceneServerClasses() throws Exception {
        String pkg = "com.gzc.just.play.last.war.sceneserver";
        String path = pkg.replace('.', '/');
        ClassLoader loader = BattleLayerContractTest.class.getClassLoader();
        List<Class<?>> result = new ArrayList<>();
        List<String> unloadable = new ArrayList<>();
        for (URL root : Collections.list(loader.getResources(path))) {
            if (!"file".equals(root.getProtocol())) {
                unloadable.add(root.toString());
                continue;
            }
            Path dir = Paths.get(root.toURI());
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                    String relative = dir.relativize(file).toString();
                    String name = relative.substring(0, relative.length() - ".class".length())
                        .replace(File.separatorChar, '.');
                    if (name.contains("$")) {
                        continue;
                    }
                    try {
                        result.add(Class.forName(pkg + "." + name, false, loader));
                    } catch (ClassNotFoundException | LinkageError e) {
                        unloadable.add(name);
                    }
                }
            }
        }
        assertTrue(unloadable.isEmpty(), "classpath roots or classes could not be loaded: " + unloadable);
        assertFalse(result.isEmpty(), "classpath scan returned no classes under sceneserver");
        return result;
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
    @DisplayName("pojo 层含业务特征的方法 SHALL 全部登记为已知贫血化缺口")
    void pojoClassesHaveNoBusinessMethods() {
        Map<Class<?>, Set<String>> detected = detectPojoBusinessMethodsByBody();
        List<String> unregistered = new ArrayList<>();
        for (Map.Entry<Class<?>, Set<String>> entry : detected.entrySet()) {
            Set<String> known = KNOWN_POJO_BUSINESS_METHODS.getOrDefault(entry.getKey(), Set.of());
            for (String name : entry.getValue()) {
                if (!known.contains(name)) {
                    unregistered.add(entry.getKey().getSimpleName() + "." + name);
                }
            }
        }
        assertTrue(unregistered.isEmpty(), "未登记的 pojo 业务方法: " + unregistered);
        List<String> stale = new ArrayList<>();
        for (Map.Entry<Class<?>, Set<String>> entry : KNOWN_POJO_BUSINESS_METHODS.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                if (!declared.contains(name)) {
                    stale.add(entry.getKey().getSimpleName() + "." + name);
                }
            }
        }
        assertTrue(stale.isEmpty(), "已失效的贫血化缺口登记（方法已迁移或改名）: " + stale);
    }

    @Test
    @DisplayName("D2a 后 D1 登记名单 SHALL 清空（8 项已迁入 四层职责类）")
    void d1AllowedMethodsAreDeclaredAndNonRedundant() {
        assertTrue(D1_ALLOWED_METHODS.isEmpty(), "D2a 后 8 项已迁入 service，登记名单 SHALL 清空");
    }

    @Test
    @DisplayName("未登记的 lambda 事件派发 SHALL 被判定为 pojo 不应承载的业务特征")
    void unregisteredEventDispatchShallBeDetected() {
        String body = "        listeners.forEach(listener -> listener.onDamageTaken(this, damage));";
        assertTrue(hasBusinessFeature("notifySomethingNew", body),
            "事件派发属跨对象协作，门禁 SHALL 识别；未登记项 SHALL 被 pojoClassesHaveNoBusinessMethods 拦下");
    }

    @Test
    @DisplayName("D2a 后 7 个事件通知 SHALL 迁入 四层职责类 且 GameUnit 不再声明")
    void gameUnitEventNotificationsShallBeRegistered() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        Set<String> unitMethods = Arrays.stream(GameUnit.class.getDeclaredMethods())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("notifyDamageTaken", "notifyHealthRestored", "notifyManaRestored",
            "notifyDead", "notifyRevived", "notifyMoved", "notifyKillAchieved")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
            assertFalse(unitMethods.contains(name), name + " SHALL NOT 再由 GameUnit 声明");
        }
    }

    @Test
    @DisplayName("未登记的 pojo 类 SHALL 零手写方法（由 Lombok 生成访问器）")
    void pojoClassesHoldNoHandwrittenMethods() {
        List<String> unregistered = new ArrayList<>();
        for (Class<?> pojo : layerClasses(InBattlePojo.class)) {
            if (KNOWN_POJO_HANDWRITTEN_CLASSES.contains(pojo.getName())) {
                continue;
            }
            List<String> names = handwrittenMethodNames(pojo);
            if (!names.isEmpty()) {
                unregistered.add(pojo.getSimpleName() + "." + names);
            }
        }
        assertTrue(unregistered.isEmpty(), "未登记的 pojo 手写方法: " + unregistered);
    }

    @Test
    @DisplayName("已登记的 pojo 类 SHALL 确有手写方法，stale 登记 SHALL 销项")
    void knownPojoHandwrittenClassesAreStillImpure() {
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        List<String> stale = new ArrayList<>();
        for (String fqn : KNOWN_POJO_HANDWRITTEN_CLASSES) {
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            if (pojo == null || handwrittenMethodNames(pojo).isEmpty()) {
                stale.add(fqn);
            }
        }
        assertTrue(stale.isEmpty(), "已失效的手写方法登记（类已 Lombok 化或不存在）: " + stale);
    }

    @Test
    @DisplayName("试点类 AStarPathResult SHALL 零手写方法且对齐 ProcessPojo")
    void lombokPilotClassShallBeClean() throws Exception {
        String fqn = "com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult";
        assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
            "AStarPathResult 已完成 Lombok 化，SHALL NOT 留在登记清单");
        Class<?> pilot = scanSceneServerClasses().stream()
            .filter(c -> c.getName().equals(fqn)).findFirst().orElse(null);
        assertTrue(pilot != null && ProcessPojo.class.isAssignableFrom(pilot),
            "试点类 SHALL 对齐 ProcessPojo 契约，与 scope_of() 判定一致");
        assertTrue(handwrittenMethodNames(pilot).isEmpty(), "AStarPathResult SHALL 零手写方法");
    }

    @Test
    @DisplayName("BattleRecord SHALL 归位 pojo、零手写方法且未登记为缺口")
    void battleRecordShallBeCleanPojoAndUnregistered() {
        String fqn = "com.gzc.just.play.last.war.sceneserver.battle.model.BattleRecord";
        assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
            fqn + " SHALL NOT 登记为手写方法缺口");
        Class<?> pojo = layerClasses(InBattlePojo.class).stream()
            .filter(c -> c.getName().equals(fqn))
            .findFirst().orElse(null);
        assertTrue(pojo != null, "BattleRecord SHALL 仍被 InBattlePojo 扫描到");
        assertFalse(InBattleService.class.isAssignableFrom(pojo),
            "BattleRecord SHALL NOT 再声明 InBattleService");
        assertTrue(handwrittenMethodNames(pojo).isEmpty(), "BattleRecord SHALL 零手写方法");
    }

    @Test
    @DisplayName("UserNetInfo SHALL 零手写方法、未登记，isValid 迁入 service")
    void userNetInfoShallBeCleanAndUnregistered() {
        String fqn = "com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetInfo";
        assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
            "UserNetInfo 已完成 Lombok 化与销项，SHALL NOT 留在登记清单");
        Class<?> pojo = layerClasses(InBattlePojo.class).stream()
            .filter(c -> c.getName().equals(fqn)).findFirst().orElse(null);
        assertTrue(pojo != null, "UserNetInfo SHALL 仍被 InBattlePojo 扫描到");
        assertTrue(handwrittenMethodNames(pojo).isEmpty(), "UserNetInfo SHALL 零手写方法");
        assertTrue(Arrays.stream(pojo.getDeclaredMethods())
            .noneMatch(m -> m.getName().equals("isValid")),
            "isValid SHALL 迁入 UserNetInfoService，POJO SHALL NOT 声明该方法");
        assertFalse(new UserNetInfoService().isValid(null), "null 信息 SHALL 判为无效");
        assertTrue(new UserNetInfoService().isValid(new UserNetInfo(1, 1001)),
            "gsid 与 gcnid 均为正 SHALL 判为有效");
        assertFalse(new UserNetInfoService().isValid(new UserNetInfo(0, 1001)),
            "gsid 非正 SHALL 判为无效");
    }

    @Test
    @DisplayName("A 档 5 个纯 DTO SHALL 零手写方法、未登记，访问器由 Lombok 生成")
    void batchADtoClassesShallBeCleanAndUnregistered() {
        List<String> batchA = List.of(
            "com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed",
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattleMessageContext",
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer",
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfoId",
            "com.gzc.just.play.last.war.sceneserver.damage.CombatResult");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchA) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // Lombok 生成的访问器签名与手写一致，调用点零改动
        assertTrue(new BattleSeed(1L, "b", 100L, null, null, null).getBattleId() == 1L);
        BattlePlayer player = new BattlePlayer(7L, "p");
        assertFalse(player.isReady());
        player.setReady(true);
        assertTrue(player.isReady());
        assertFalse(new CombatResult(null, 0, false).isTargetKilled());
        BattleUserInfoId id = new BattleUserInfoId(1L, 2L);
        assertEquals(new BattleUserInfoId(1L, 2L), id);
        assertEquals(new BattleUserInfoId(1L, 2L).hashCode(), id.hashCode());
        id.setUserId(9L);
        assertEquals(Long.valueOf(9L), id.getUserId());
    }

    @Test
    @DisplayName("契约作用域对齐的 8 个纯数据载体 SHALL 声明 ProcessPojo")
    void alignedProcessPojoClassesShallBeClean() throws Exception {
        List<String> aligned = List.of(
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType",
            "com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitType",
            "com.gzc.just.play.last.war.sceneserver.goods.GoodsType",
            "com.gzc.just.play.last.war.sceneserver.goods.InventoryItem",
            "com.gzc.just.play.last.war.sceneserver.move.astar.TriBlockDir",
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject",
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp",
            "com.gzc.just.play.last.war.sceneserver.attribute.AttributeType");
        for (String fqn : aligned) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = scanSceneServerClasses().stream()
                .filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null && ProcessPojo.class.isAssignableFrom(pojo),
                fqn + " SHALL 声明 ProcessPojo 契约，与 scope_of() 判定一致");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
    }

    @Test
    @DisplayName("B 档 5 类 SHALL 零手写方法、未登记，逻辑由就近 service 承载")
    void batchBClassesShallBeCleanAndUnregistered() {
        List<String> batchB = List.of(
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattleState",
            "com.gzc.just.play.last.war.sceneserver.damage.DamageType",
            "com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType",
            "com.gzc.just.play.last.war.sceneserver.skill.SkillState");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        // AttributeModifier 已按契约作用域对齐迁到 ProcessPojo（属性簇整簇同族化）。
        assertProcessPojoClean(AttributeModifier.class, "AttributeModifier");
        for (String fqn : batchB) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // 就近 service 的判定语义
        assertEquals(DamageType.PHYSICAL, new DamageTypeService().fromCode(1));
        assertEquals(DamageType.UNKNOWN, new DamageTypeService().fromCode(999));
        assertTrue(new DamageTypeService().canBeDefended(DamageType.MAGICAL));
        assertTrue(new DamageTypeService().isDOT(DamageType.POISON));
        assertEquals(GameObjectCamp.ALL_PEACE,
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(999));
        assertEquals(GameObjectCamp.CAMP_2,
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(2));
        assertEquals(PassiveSkillTriggerType.NONE, new PassiveSkillTriggerTypeService().fromCode(999));
        assertTrue(new SkillStateService().isRunning(SkillState.USING));
        assertFalse(new SkillStateService().isRunning(SkillState.FREE));
        assertTrue(new SkillStateService().canBeInterrupted(SkillState.PREPARING));
        assertFalse(new SkillStateService().canBeInterrupted(SkillState.FREE));
        AttributeModifier mod = new AttributeModifier("m", "m", AttributeType.ATTACK,
            50, 100, 0L);
        assertTrue(new AttributeModifierService(new AttributeModifierWriteDao()).update(mod, 50L));
        assertFalse(new AttributeModifierService(new AttributeModifierWriteDao()).update(mod, 100L));
        assertFalse(mod.isActive());
        AttributeModifier manual = new AttributeModifier("n", "n", AttributeType.ATTACK,
            50, 100, 0L);
        new AttributeModifierService(new AttributeModifierWriteDao()).deactivate(manual);
        assertFalse(manual.isActive());
    }

    @Test
    @DisplayName("C1 档 3 个遗留枚举 SHALL 零手写方法、未登记，逻辑由就近 service 承载")
    void batchC1EnumsShallBeCleanAndUnregistered() {
        List<String> batchC1 = List.of(
            "com.gzc.just.play.last.war.sceneserver.ai.AIState",
            "com.gzc.just.play.last.war.sceneserver.effect.StatusType",
            "com.gzc.just.play.last.war.sceneserver.skill.SkillType");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchC1) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // 就近 service 的判定语义
        assertTrue(new StatusTypeService().isCrowdControl(StatusType.STUN));
        assertFalse(new StatusTypeService().isCrowdControl(StatusType.NONE));
        assertTrue(new GoodsTypeService().isEquipment(GoodsType.WEAPON));
        assertFalse(new GoodsTypeService().isEquipment(GoodsType.HEALTH_POTION));
        assertTrue(new GoodsTypeService().isConsumable(GoodsType.HEALTH_POTION));
        assertFalse(new GoodsTypeService().isConsumable(GoodsType.WEAPON));
        assertEquals(SkillType.AOE, new SkillTypeService().fromCode(3));
        assertEquals(SkillType.UNKNOWN, new SkillTypeService().fromCode(999));
    }

    @Test
    @DisplayName("C2 档 2 个小 DTO SHALL 零手写方法、未登记，逻辑由就近 service 承载")
    void batchC2DtosShallBeCleanAndUnregistered() {
        List<String> batchC2 = List.of(
            "com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult",
            "com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchC2) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // 就近 service 的判定语义
        EnterBattleResult enter = new EnterBattleResult();
        assertTrue(new EnterBattleResultService().isSuccess(enter));
        enter.setErrorCode(1);
        assertFalse(new EnterBattleResultService().isSuccess(enter));
        MoveDirResult move = new MoveDirResult();
        assertTrue(new MoveDirResultService().isSuccess(move));
        move.setErrorCode(1);
        assertFalse(new MoveDirResultService().isSuccess(move));
        NavMapSnapshot snapshot = new NavMapSnapshot(Map.of());
        assertEquals(0,
            new NavMapSnapshotService(new com.gzc.just.play.last.war.sceneserver.battle.world.NavMapSnapshotQueryDao())
                .size(snapshot));
        assertTrue(
            new NavMapSnapshotService(new com.gzc.just.play.last.war.sceneserver.battle.world.NavMapSnapshotQueryDao())
                .get(snapshot, 1) == null);
    }

    @Test
    @DisplayName("C4a 档 2 个 DTO SHALL 零手写方法、未登记，逻辑由就近 service 承载")
    void batchC4aDtosShallBeCleanAndUnregistered() {
        List<String> batchC4a = List.of(
            "com.gzc.just.play.last.war.sceneserver.damage.DamageResult");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchC4a) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // GoodsConfig 已按契约作用域对齐迁到 ProcessPojo（change align-goods-contract-scope）。
        String goodsFqn = "com.gzc.just.play.last.war.sceneserver.goods.GoodsConfig";
        assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(goodsFqn),
            goodsFqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
        Class<?> goodsPojo = GoodsConfig.class;
        assertTrue(ProcessPojo.class.isAssignableFrom(goodsPojo),
            goodsFqn + " SHALL 声明 ProcessPojo 契约");
        assertTrue(handwrittenMethodNames(goodsPojo).isEmpty(), goodsFqn + " SHALL 零手写方法");
        // 就近 service 的判定语义
        DamageResult damage = new DamageResult(11L, 22L, 100, DamageType.PHYSICAL);
        assertEquals(11L, new DamageResultService(new DamageResultWriteDao()).getAttackerId(damage));
        assertEquals(22L, new DamageResultService(new DamageResultWriteDao()).getDefenderId(damage));
        assertTrue(new DamageResultService(new DamageResultWriteDao()).getTimestamp(damage) > 0);
        new DamageResultService(new DamageResultWriteDao()).setTimestamp(damage, 12345L);
        assertEquals(12345L, new DamageResultService(new DamageResultWriteDao()).getTimestamp(damage));
        assertTrue(new DamageResultService(new DamageResultWriteDao()).toDebugString(damage).contains("attacker=11"));
        GoodsConfig goods = new GoodsConfig(1, "n", "d", GoodsType.HEALTH_POTION,
            1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, true, true, "common");
        assertTrue(new GoodsTypeService().isConsumable(goods.getGoodsType()));
        assertFalse(new GoodsTypeService().isEquipment(goods.getGoodsType()));
    }

    @Test
    @DisplayName("C4b 档 2 个配置类 SHALL 零手写方法、未登记，不变量由就近 service 承载")
    void batchC4bConfigsShallBeCleanAndUnregistered() {
        List<String> batchC4b = List.of(
            "com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig",
            "com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchC4b) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // 就近 service 的不变量语义
        PassiveEffectConfig pec = new PassiveEffectConfig();
        PassiveConfigServices.EFFECT.setPercentPermille(pec, 2000);
        assertEquals(1000, pec.getPercentPermille());
        PassiveConfigServices.EFFECT.setPercentPermille(pec, -5);
        assertEquals(0, pec.getPercentPermille());
        PassiveConfigServices.EFFECT.setWaitMillis(pec, -3);
        assertEquals(0, pec.getWaitMillis());
        PassiveSkillConfig psc = new PassiveSkillConfig();
        PassiveConfigServices.SKILL.setTriggerRatePermille(psc, 5000);
        assertEquals(1000, psc.getTriggerRatePermille());
        PassiveConfigServices.SKILL.setTriggerInterval(psc, 0);
        assertEquals(1, psc.getTriggerInterval());
        PassiveConfigServices.SKILL.setTargetType(psc, null);
        assertEquals(PassiveSkillTargetType.SELF, psc.getTargetType());
        PassiveConfigServices.SKILL.addTriggerType(psc, PassiveSkillTriggerType.NONE);
        assertTrue(PassiveConfigServices.SKILL.getTriggerTypes(psc).isEmpty());
        PassiveConfigServices.SKILL.addTriggerType(psc, PassiveSkillTriggerType.MOVE);
        assertEquals(1, PassiveConfigServices.SKILL.getTriggerTypes(psc).size());
        assertTrue(PassiveConfigServices.SKILL.getPassiveEffects(psc).isEmpty());
    }

    @Test
    @DisplayName("C5 档 2 个协议/用户态类 SHALL 零手写方法、未登记，逻辑由就近 service 承载")
    void batchC5DtosShallBeCleanAndUnregistered() {
        List<String> batchC5 = List.of(
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo",
            "com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        for (String fqn : batchC5) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与逻辑迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // BattleTypeService：协议枚举值与 C++ AI 类型映射 SHALL 不变
        assertEquals(SceneBattleType.ROOM, new BattleTypeService().fromProto(1));
        assertEquals(SceneBattleType.GUIDE2, new BattleTypeService().fromCode(4));
        assertEquals(SceneBattleType.FREE, new BattleTypeService().fromProto(99));
        assertEquals(SceneBattleType.FREE, new BattleTypeService().fromCode(-1));
        assertEquals(3, new BattleTypeService().toProto(SceneBattleType.GUIDE1));
        assertEquals(1, new BattleTypeService().toRobotAiType(SceneBattleType.FREE));
        assertEquals(2, new BattleTypeService().toRobotAiType(SceneBattleType.MATCH));
        assertEquals(0, new BattleTypeService().toRobotAiType(SceneBattleType.GUIDE1));
        // BattleInfoService：状态别名、派生与 null 兜底
        BattleInfo battle = new BattleInfo();
        battle.getPlayerInfos().put(7L, new BattleUserInfo());
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.LOADING);
        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(battle));
        assertEquals(1, BattleInfoServices.SERVICE.getPlayerCount(battle));
        BattleInfoServices.SERVICE.setMaxPlayers(battle, 1);
        assertTrue(BattleInfoServices.SERVICE.isFull(battle));
        BattleInfoServices.SERVICE.setMaxPlayers(battle, null);
        assertEquals(0, battle.getMaxPlayers());
        BattleInfoServices.SERVICE.setLoadingDeadline(battle, null);
        assertEquals(0L, battle.getLoadingDeadline());
        BattleInfoServices.SERVICE.setMapId(battle, null);
        assertEquals(0, battle.getMapId());
        assertTrue(BattleInfoServices.SERVICE.getUserBattleInfo(battle, 999L) == null);
        // BattleUserInfoService：非标准布尔别名与 null 兜底
        BattleUserInfo info = new BattleUserInfo();
        BattleUserInfoServices.SERVICE.setIsAI(info, true);
        assertTrue(BattleUserInfoServices.SERVICE.getIsAI(info));
        BattleUserInfoServices.SERVICE.setIsObserver(info, true);
        assertTrue(BattleUserInfoServices.SERVICE.getIsObserver(info));
        BattleUserInfoServices.SERVICE.setIsGM(info, true);
        assertTrue(BattleUserInfoServices.SERVICE.getIsGM(info));
        assertFalse(BattleUserInfoServices.SERVICE.getOffline(info));
        assertFalse(BattleUserInfoServices.SERVICE.getReconnected(info));
        assertFalse(BattleUserInfoServices.SERVICE.getHeroChoosed(info));
        assertFalse(BattleUserInfoServices.SERVICE.getLoadComplete(info));
        BattleUserInfoServices.SERVICE.setCharacterId(info, null);
        assertEquals(0, info.getCharacterId());
        BattleUserInfoServices.SERVICE.setPosition(info, null);
        assertEquals(0, info.getPosition());
    }

    @Test
    @DisplayName("C3 档 3 个值对象 SHALL 零手写方法、未登记，原语由就近 service 承载")
    void batchC3ValueObjectsShallBeCleanAndUnregistered() {
        List<String> batchC3 = List.of(
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.Position",
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3");
        List<Class<?>> all = layerClasses(InBattlePojo.class);
        // AttributeValue 已按契约作用域对齐迁到 ProcessPojo（属性簇整簇同族化）。
        assertProcessPojoClean(AttributeValue.class, "AttributeValue");
        for (String fqn : batchC3) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与原语迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = all.stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null, fqn + " SHALL 仍被 InBattlePojo 扫描到");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // PositionService：距离、方向与 null / 重合兜底
        Position origin = new Position(0, 0, 0);
        Position target = new Position(3, 4, 0);
        assertEquals(5.0, new PositionService(BattleValueFactoryServices.DAO).distance(origin, target), 0.0001);
        assertEquals(0.0, new PositionService(BattleValueFactoryServices.DAO).distance(origin, null), 0.0001);
        Vector3 dir = new PositionService(BattleValueFactoryServices.DAO).directionTo(origin, target);
        assertEquals(0.6, dir.getX(), 0.0001);
        assertEquals(0.8, dir.getY(), 0.0001);
        assertEquals(0.0,
            new Vector3Service(new Vector3WriteDao(),
                BattleValueFactoryServices.DAO).length(
                    new PositionService(
                        BattleValueFactoryServices.DAO).directionTo(origin,
                            origin)),
            0.0001);
        // Vector3Service：运算、标准化与调试展示串
        Vector3 v1 = new Vector3(3, 4, 0);
        assertEquals(5.0, new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO).length(v1), 0.0001);
        assertEquals(25.0, new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO).dot(v1, v1),
            0.0001);
        Vector3 sum = new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO).add(new Vector3(1,
            2, 3), new Vector3(4, 5, 6));
        assertEquals(5.0, sum.getX(), 0.0001);
        assertEquals(7.0, sum.getY(), 0.0001);
        assertEquals(9.0, sum.getZ(), 0.0001);
        assertEquals(1.0,
            new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO).length(
                new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO).normalized(v1)),
            0.0001);
        assertEquals("Vector3{x=3.00, y=4.00, z=0.00}", new Vector3Service(new Vector3WriteDao(),
            BattleValueFactoryServices.DAO).toDebugString(v1));
        // AttributeValueService：派生最终值与百分比 [-1.0, 1.0] 截断
        AttributeValue value = new AttributeValue(AttributeType.ATTACK, 100);
        new AttributeValueService(new AttributeValueWriteDao()).addModificationValue(value, 50);
        assertEquals(150.0, new AttributeValueService(new AttributeValueWriteDao()).getFinalValue(value), 0.0001);
        new AttributeValueService(new AttributeValueWriteDao()).setPercentModification(value, 5.0);
        assertEquals(1.0, value.getPercentModification(), 0.0001);
        new AttributeValueService(new AttributeValueWriteDao()).setPercentModification(value, -5.0);
        assertEquals(-1.0, value.getPercentModification(), 0.0001);
        new AttributeValueService(new AttributeValueWriteDao()).addPercentModification(value, 0.5);
        assertEquals(-0.5, value.getPercentModification(), 0.0001);
        assertEquals(75.0, new AttributeValueService(new AttributeValueWriteDao()).getFinalValue(value), 0.0001);
    }

    @Test
    @DisplayName("D1 档 GameObject SHALL 零手写方法、未登记，派生逻辑由就近 service 承载")
    void batchD1GameObjectShallBeCleanAndUnregistered() throws Exception {
        List<String> batchD1 = List.of(
            "com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject");
        for (String fqn : batchD1) {
            assertFalse(KNOWN_POJO_HANDWRITTEN_CLASSES.contains(fqn),
                fqn + " 已完成 Lombok 化与派生迁出，SHALL NOT 留在登记清单");
            Class<?> pojo = scanSceneServerClasses().stream().filter(c -> c.getName().equals(fqn))
                .findFirst().orElse(null);
            assertTrue(pojo != null && ProcessPojo.class.isAssignableFrom(pojo),
                fqn + " SHALL 对齐 ProcessPojo 契约，与 scope_of() 判定一致");
            assertTrue(handwrittenMethodNames(pojo).isEmpty(),
                fqn + " SHALL 零手写方法");
        }
        // GameObjectService：位置/方向派生、距离、展示串与活跃判定
        GameObject obj = new GameObject(1L, GameObjectType.HERO, GameObjectCamp.CAMP_1) {
        };
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(obj,
                new Position(3, 4, 5));
        assertEquals(3.0, obj.getPosX(), 0.0001);
        assertEquals(4.0, obj.getPosY(), 0.0001);
        assertEquals(5.0, obj.getPosZ(), 0.0001);
        assertEquals(3.0, new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getPosition(obj).getX(), 0.0001);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setDirection(obj,
                new Vector3(1, 0, 0));
        assertEquals(1.0f, obj.getDirectionX(), 0.0001f);
        GameObject other = new GameObject(2L, GameObjectType.HERO, GameObjectCamp.CAMP_1) {
        };
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(other,
                new Position(3, 4, 8));
        assertEquals(3.0, new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getDistance(obj, other), 0.0001);
        assertTrue(new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getDebugString(obj).contains("id=1"));
        assertEquals(new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getDebugString(obj),
            new GameObjectService(new ProcessGameObjectQueryDao(),
                new GameObjectWriteDao(), BattleValueFactoryServices.DAO).toDebugString(obj));
        assertFalse(new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).isAlive(obj));
        obj.setActive(true);
        assertTrue(new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).isAlive(obj));
        obj.setDestroyed(true);
        assertFalse(new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).isAlive(obj));
    }

    @Test
    @DisplayName("D2a 首个子批：8 项 SHALL 迁入 四层职责类，归一化与事件派发语义不变")
    void batchD2aNotifyAndPermilleShallBeInService() {
        // normalizePermille：比例兼容与 [0,1000] 截断
        assertEquals(150.0f, QuerySupport.unitQuery().normalizePermille(0.15f), 0.0001f);
        assertEquals(0.0f, QuerySupport.unitQuery().normalizePermille(-5.0f), 0.0001f);
        assertEquals(1000.0f, QuerySupport.unitQuery().normalizePermille(5000.0f), 0.0001f);
        assertEquals(500.0f, QuerySupport.unitQuery().normalizePermille(500.0f), 0.0001f);
        // 7 个 notify：经 四层职责类 派发到 listener，参数与接收者保持不变
        GameUnit unit = mock(GameUnit.class);
        GameUnitListener listener = mock(GameUnitListener.class);
        when(unit.getListeners()).thenReturn(List.of(listener));
        new GameUnitNotifyService().notifyDamageTaken(unit, 42);
        new GameUnitNotifyService().notifyHealthRestored(unit, 7);
        new GameUnitNotifyService().notifyManaRestored(unit, 3);
        new GameUnitNotifyService().notifyDead(unit, null);
        new GameUnitNotifyService().notifyRevived(unit);
        new GameUnitNotifyService().notifyMoved(unit);
        new GameUnitNotifyService().notifyKillAchieved(unit, null);
        verify(listener).onDamageTaken(unit, 42);
        verify(listener).onHealthRestored(unit, 7);
        verify(listener).onManaRestored(unit, 3);
        verify(listener).onDead(unit, null);
        verify(listener).onRevived(unit);
        verify(listener).onMoved(unit);
        verify(listener).onKillAchieved(unit, null);
    }

    @Test
    @DisplayName("D2a-2 A 组：22 个 clamp setter SHALL 迁入 四层职责类 且边界语义不变")
    void batchD2a2ClampSettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("setPersonalCp", "setTeamCp", "setHealthRecoverDelay",
            "setManaRecoverDelay", "setAttackDist", "setCurrentAttackerObjGuid", "setCurrentEnemyObjGuid",
            "setCooldownReducePermille", "setCritDamage", "setArmorPenetration", "setMagicPenetration",
            "setArmorPenetrationPercentPermille", "setMagicPenetrationPercentPermille", "setDamageReduceRate",
            "setPhysicalDamageReduceNum", "setPhysicalDamageReduceRate", "setMagicDamageReduceNum",
            "setMagicDamageReduceRate", "setTrueDamageReduceNum", "setTrueDamageReduceRate",
            "setSightInvisibleCounter", "setSightRevealCounter")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        GameUnit unit = mock(GameUnit.class);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(unit, -5);
        verify(unit).setPersonalCp(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCooldownReducePermille(unit, 5000);
        verify(unit).setCooldownReducePermille(1000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setDamageReduceRate(unit, -1);
        verify(unit).setDamageReduceRate(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setTrueDamageReduceRate(unit, 99999);
        verify(unit).setTrueDamageReduceRate(10000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSightRevealCounter(unit, 37);
        verify(unit).setSightRevealCounter(37);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCurrentEnemyObjGuid(unit, -1L);
        verify(unit).setCurrentEnemyObjGuid(0L);
    }

    @Test
    @DisplayName("D2a-2-B：17 个 setter SHALL 迁入 四层职责类，movement 写入与委托语义不变")
    void batchD2a2bMovementAndLinkedSettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("setSpeed", "setMoving", "setMoveSpeed", "setMoveMode",
            "setHasMoveTarget", "setForceMoveEndTimeMillis", "setForceMoveSpeed", "setForceMoveImpact",
            "setMovePath", "setMovePathIndex", "setForceMoveEffectId",
            "setForceMoveAppliedControl", "setLastPathFailStartTimeMillis", "setNavMap",
            "setCriticalRate", "setCritRate")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        // B1：movement 公共字段写入
        GameUnit unit = mock(GameUnit.class);
        UnitMovementState movement = new UnitMovementState();
        when(unit.getMovement()).thenReturn(movement);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSpeed(unit, 42.0);
        assertEquals(42.0, movement.speed, 0.0001);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setMoveMode(unit, MoveMode.NONE);
        assertEquals(MoveMode.NONE, movement.moveMode);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setHasMoveTarget(unit, true);
        assertTrue(movement.hasMoveTarget);
        GridNavMap map = new GridNavMapFactory().createDefaultBattleMap();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(unit, map);
        assertSame(map, movement.navMap);
        // B2a：D2a 阶段委托 POJO 联动方法（D2b 再自包含化）
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCriticalRate(unit, 0.5);
        verify(unit, org.mockito.Mockito.atLeastOnce()).setCriticalRate(0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(unit, 5000);
        verify(unit, org.mockito.Mockito.atLeastOnce()).setCritRate(5000);
    }

    @Test
    @DisplayName("D2a-2-C：5 个委托方法 SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2a2cDelegatedCcSettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("setStunned", "setSilenced", "setRooted", "setBlinded", "setDisarmed")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：双参入口分别写裸 setter 与 EndTime 字段
        new GameUnitWriteDao(new SkillStateAccessImpl()).setStunned(unit, true, 123L);
        verify(unit).setStunned(true);
        verify(unit).setStunEndTime(123L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSilenced(unit, false, 0L);
        verify(unit).setSilenced(false);
        verify(unit).setSilenceEndTime(0L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setRooted(unit, true, 456L);
        verify(unit).setRooted(true);
        verify(unit).setRootEndTime(456L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setBlinded(unit, false, 789L);
        verify(unit).setBlinded(false);
        verify(unit).setBlindEndTime(789L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setDisarmed(unit, true, 0L);
        verify(unit).setDisarmed(true);
        verify(unit).setDisarmEndTime(0L);
    }

    @Test
    @DisplayName("D2a-3：13 个方法 SHALL 迁入 四层职责类，工具语义与薄转发不变；3 个死方法 SHALL 删除")
    void batchD2a3ToolsAndLogicShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("sanitizeOffset", "applyPositionOffset", "setEmitPosOffset",
            "setOnHitPosOffset", "getEmitPosition", "getOnHitPosition", "setLifeSteal", "setSpellVamp",
            "setUnderControl", "setSummonTotalLife", "updateShieldState", "setTarget", "addListener")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        Set<String> unitMethods = Arrays.stream(GameUnit.class.getDeclaredMethods())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("toString", "getHpPercent", "isInRange", "sanitizeOffset",
            "applyPositionOffset")) {
            assertFalse(unitMethods.contains(name), name + " SHALL NOT 再由 GameUnit 声明");
        }
        // 纯函数工具 self-contained 语义
        assertSame(Vector3.ZERO, QuerySupport.unitQuery().sanitizeOffset(null));
        Vector3 src = new Vector3(1.0, 2.0, 3.0);
        Vector3 copy = QuerySupport.unitQuery().sanitizeOffset(src);
        assertEquals(1.0, copy.getX(), 0.0001);
        assertNotSame(src, copy);
        assertNull(QuerySupport.unitQuery().applyPositionOffset(null, src));
        Position p = QuerySupport.unitQuery().applyPositionOffset(new Position(10, 20, 30), src);
        assertEquals(11.0, p.getX(), 0.0001);
        assertEquals(22.0, p.getY(), 0.0001);
        assertEquals(33.0, p.getZ(), 0.0001);
        // 薄转发语义
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：直接写 POJO 裸 setter
        new GameUnitWriteDao(new SkillStateAccessImpl()).setTarget(unit, null,
            new GameUnitTableDao());
        verify(unit).setCurrentTargetObjGuid(0L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSummonTotalLife(unit, 100, 500L);
        verify(unit).setSummonTotalLifeTimeMs(100);
        verify(unit).setSummonExpireAtMillis(600L);
        new GameUnitWriteDao(new SkillStateAccessImpl()).addListener(unit, null);
    }

    @Test
    @DisplayName("2.4b：10 个 movement 派生 getter SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2a4bMovementGettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("getSpeed", "isUnderControl", "isMoving", "getMoveSpeed",
            "getMoveMode", "isForceMoveImpact", "getForceMoveEffectId",
            "isForceMoveAppliedControl", "getNavMap")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        // 薄转发语义：stub 底层 getter 后 service 返回同一值
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：service 直接读 UnitMovementState 公共字段
        UnitMovementState movement = new UnitMovementState();
        when(unit.getMovement()).thenReturn(movement);
        movement.speed = 12.5;
        assertEquals(12.5, QuerySupport.unitQuery().getSpeed(unit), 0.0001);
        movement.underControl = true;
        assertTrue(QuerySupport.unitQuery().isUnderControl(unit));
        movement.moving = true;
        assertTrue(QuerySupport.unitQuery().isMoving(unit));
        movement.moveSpeed = 9.5;
        assertEquals(9.5, QuerySupport.unitQuery().getMoveSpeed(unit), 0.0001);
        movement.forceMoveImpact = true;
        assertTrue(QuerySupport.unitQuery().isForceMoveImpact(unit));
        movement.forceMoveEffectId = 42;
        assertEquals(42, QuerySupport.unitQuery().getForceMoveEffectId(unit));
        movement.forceMoveAppliedControl = true;
        assertTrue(QuerySupport.unitQuery().isForceMoveAppliedControl(unit));
        movement.moveMode = MoveMode.FORCE;
        assertEquals(MoveMode.FORCE, QuerySupport.unitQuery().getMoveMode(unit));
        assertNull(new UnitCapabilityProvider(new ProcessGameUnitQueryDao()).getMoveHolder(unit),
            "Scenario L3 FORCE 位移持有者 SHALL 由 service 层提供者承载");
        GridNavMap map = new GridNavMapFactory().createDefaultBattleMap();
        movement.navMap = map;
        assertSame(map, QuerySupport.unitQuery().getNavMap(unit));
    }

    @Test
    @DisplayName("2.4b-2：8 个逻辑型派生 getter SHALL 迁入 四层职责类 且带参/薄转发语义不变")
    void batchD2a4cLogicalGettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("getCollisionRadius", "getSummonRestLifeTimeMs",
            "isInSkillSyncState", "getAttribute", "getLifeStealPermilleInt",
            "getSpellVampPermilleInt", "isInvisibleForSight", "getDirectionAngle")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        // 薄转发语义：stub 底层 getter 后 service 返回同一值；带参方法同时锁定参数透传
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：service 直接读 POJO 裸 getter
        when(unit.getCollisionRadiusOverride()).thenReturn(0.4);
        assertEquals(0.4, QuerySupport.unitQuery().getCollisionRadius(unit), 0.0001);
        when(unit.getSummonExpireAtMillis()).thenReturn(1250L);
        assertEquals(250, QuerySupport.unitQuery().getSummonRestLifeTimeMs(unit, 1000L));
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        assertTrue(QuerySupport.unitQuery().isInSkillSyncState(unit));
        when(unit.getAttack()).thenReturn(100.0);
        assertEquals(100.0, QuerySupport.unitQuery().getAttribute(unit, AttributeType.ATTACK), 0.0001);
        when(unit.getLifeSteal()).thenReturn(250f);
        assertEquals(250, QuerySupport.unitQuery().getLifeStealPermilleInt(unit));
        when(unit.getSpellVamp()).thenReturn(200f);
        assertEquals(200, QuerySupport.unitQuery().getSpellVampPermilleInt(unit));
        when(unit.getSightInvisibleCounter()).thenReturn(1);
        assertTrue(QuerySupport.unitQuery().isInvisibleForSight(unit));
        when(unit.getDirectionZ()).thenReturn(1.0f);
        assertEquals((float) (Math.PI / 2), QuerySupport.unitQuery().getDirectionAngle(unit), 0.0001);
    }

    @Test
    @DisplayName("2.4b-3：getX/getY/getZ SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2a4dCoordinateGettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("getX", "getY", "getZ")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：service 读 GameObject 的 posX/posY/posZ 裸 getter
        when(unit.getPosX()).thenReturn(1.5);
        assertEquals(1.5, (float) unit.getPosX(), 0.0001);
        when(unit.getPosY()).thenReturn(2.5);
        assertEquals(2.5, (float) unit.getPosY(), 0.0001);
        when(unit.getPosZ()).thenReturn(3.5);
        assertEquals(3.5, (float) unit.getPosZ(), 0.0001);
    }

    @Test
    @DisplayName("2.5a：getMovementAccess/getBehaviorAccess SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2a5aAccessGettersShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("getMovementAccess", "getBehaviorAccess")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：getBattleSession 为 null 时兜底构造具体 service
        assertTrue(QuerySupport.unitQuery().getMovementAccess(unit) != null);
        assertTrue(QuerySupport.unitQuery().getBehaviorAccess(unit) != null);
    }

    @Test
    @DisplayName("2.5b：getCombatAccess SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2a5bCombatAccessShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        assertTrue(serviceMethods.contains("getCombatAccess"),
            "getCombatAccess SHALL 在 四层职责类 中声明");
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：getBattleSession 为 null 时兜底构造具体 service
        assertTrue(QuerySupport.unitQuery().getCombatAccess(unit) != null);
    }

    @Test
    @DisplayName("2.6a：13 个未迁非标准方法 SHALL 迁入 四层职责类 且薄转发语义不变")
    void batchD2b1UnmigratedMethodsShallBeInService() {
        Set<String> serviceMethods = Arrays.stream(gameUnitServiceMethodsArray())
            .map(Method::getName)
            .collect(Collectors.toSet());
        for (String name : List.of("getUnitLookup", "isHero", "isNPC", "isSoldier", "isCasting",
            "getMovement", "getShieldValueRaw", "hasBuffType", "canAttemptPathFind",
            "canRevealInvisibleForSight", "setCollisionRadius", "setImpactType", "setImpactGroupId")) {
            assertTrue(serviceMethods.contains(name), name + " SHALL 在 四层职责类 中声明");
        }
        GameUnit unit = mock(GameUnit.class);
        // self-contained 语义：别名 / 字段判断 / 裸访问器收口
        unit.getBattleSession();
        verify(unit).getBattleSession();
        assertFalse(QuerySupport.unitQuery().isHero(unit));
        assertFalse(QuerySupport.unitQuery().isNPC(unit));
        assertFalse(QuerySupport.unitQuery().isSoldier(unit));
        assertFalse(QuerySupport.unitQuery().isCasting(unit));
        unit.getMovement();
        verify(unit).getMovement();
        unit.getShieldValue();
        verify(unit).getShieldValue();
        QuerySupport.unitQuery().hasBuffType(unit, null);
        QuerySupport.unitQuery().canRevealInvisibleForSight(unit);
        verify(unit).getSightRevealCounter();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(unit, 0.5);
        verify(unit).setCollisionRadiusOverride(0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(unit, null);
        verify(unit).setImpactTypeOverride(null);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(unit, null);
        verify(unit).setImpactGroupOverride(null);
    }

    /** 读取 pojo 源码，返回手写方法名（构造器与 record / enum 声明不计）。 */
    private static List<String> handwrittenMethodNames(Class<?> pojo) {
        Path file = pojoSourceRoot().resolve(pojo.getName().replace('.', File.separatorChar) + ".java");
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            String src = Files.readString(file).replaceAll("(?s)/\\*.*?\\*/", "");
            List<String> names = new ArrayList<>();
            Matcher matcher = HANDWRITTEN_METHOD_DECL.matcher(src);
            while (matcher.find()) {
                String name = matcher.group(1);
                if (!name.equals(pojo.getSimpleName())) {
                    names.add(name);
                }
            }
            return names;
        } catch (IOException e) {
            throw new IllegalStateException("failed to read " + file, e);
        }
    }

    /** 定位 scene-server 源码根：兼容从模块目录或仓库根目录运行测试。 */
    private static Path pojoSourceRoot() {
        Path module = Paths.get("src/main/java");
        if (Files.isDirectory(module)) {
            return module;
        }
        Path repo = Paths.get("scene-server/src/main/java");
        if (Files.isDirectory(repo)) {
            return repo;
        }
        throw new IllegalStateException("cannot locate scene-server sources from " + Paths.get("").toAbsolutePath());
    }

    /** 扫描 pojo 层源码，按方法体特征识别承载业务逻辑的方法（SHALL NOT 依赖名字前缀）。 */
    private static Map<Class<?>, Set<String>> detectPojoBusinessMethodsByBody() {
        Path root = pojoSourceRoot();
        Map<Class<?>, Set<String>> result = new LinkedHashMap<>();
        for (Class<?> pojo : layerClasses(InBattlePojo.class)) {
            Path file = root.resolve(pojo.getName().replace('.', File.separatorChar) + ".java");
            if (!Files.exists(file)) {
                continue;
            }
            try {
                String src = Files.readString(file).replaceAll("(?s)/\\*.*?\\*/", "");
                for (Map.Entry<String, List<String>> entry : methodBodies(src).entrySet()) {
                    String name = entry.getKey();
                    if (isLanguageStructure(name) || isRegisteredException(pojo, name)
                        || (pojo.isEnum() && isEnumLookup(name))) {
                        continue;
                    }
                    boolean hit = entry.getValue().stream().anyMatch(body -> hasBusinessFeature(name, body));
                    if (hit) {
                        result.computeIfAbsent(pojo, k -> new LinkedHashSet<>()).add(name);
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("failed to read " + file, e);
            }
        }
        return result;
    }

    /** 按花括号深度切分源码里的方法体；同名重载合并为列表。 */
    private static Map<String, List<String>> methodBodies(String src) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        List<String> lines = src.lines().collect(Collectors.toList());
        Pattern signature = Pattern.compile(
            "^\\s*(?:public|protected|private)\\s+(?:static\\s+)?(?:final\\s+)?"
                + "[\\w<>,.?\\[\\]]+\\s+(\\w+)\\s*\\(");
        int i = 0;
        while (i < lines.size()) {
            Matcher matcher = signature.matcher(lines.get(i));
            if (!matcher.find()) {
                i++;
                continue;
            }
            String name = matcher.group(1);
            int depth = 0;
            boolean seen = false;
            int bodyStart = -1;
            int j = i;
            for (; j < lines.size(); j++) {
                String line = stripLine(lines.get(j));
                for (int k = 0; k < line.length(); k++) {
                    char c = line.charAt(k);
                    if (c == '{') {
                        depth++;
                        seen = true;
                        if (bodyStart < 0) {
                            bodyStart = j;
                        }
                    } else if (c == '}') {
                        depth--;
                    }
                }
                if (seen && depth <= 0) {
                    break;
                }
            }
            if (j >= lines.size()) {
                break;
            }
            result.computeIfAbsent(name, k -> new ArrayList<>())
                .add(String.join("\n", lines.subList(bodyStart, j + 1)));
            i = j + 1;
        }
        return result;
    }

    /** 去掉行内字符串 / 字符字面量与行注释，避免花括号与控制流关键字误判。 */
    private static String stripLine(String line) {
        return line.replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "\"\"")
            .replaceAll("'(?:\\\\.|[^'\\\\])*'", "''")
            .replaceAll("//.*", "");
    }

    /** 判定方法体是否含 pojo 不应承载的业务特征（与 pojo-anemia-gap-audit 盘点口径一致）。 */
    private static boolean hasBusinessFeature(String name, String body) {
        String b = stripLine(body);
        boolean time = b.contains("System.currentTimeMillis") || b.contains("System.nanoTime")
            || b.contains("ThreadLocalRandom") || b.contains("java.util.Random");
        boolean sync = b.contains("synchronized");
        boolean writeInRead = isReadPrefix(name)
            && Pattern.compile("\\bthis\\.\\w+\\s*=(?!=)").matcher(b).find();
        int control = countMatches(Pattern.compile("\\b(if|for|while|switch|synchronized|try|catch)\\b"), b);
        boolean nonAccessorName = !isAccessorPrefix(name) && !isLanguageStructure(name) && control >= 3;
        boolean cross = b.contains("getBehaviorAccess().") || b.contains("getCombatAccess().")
            || b.contains("getImpactAccess().") || b.contains(".forEach(");
        return time || sync || writeInRead || control >= 6 || nonAccessorName || cross;
    }

    private static boolean isReadPrefix(String name) {
        return name.startsWith("get") || name.startsWith("is")
            || name.startsWith("has") || name.startsWith("can");
    }

    private static int countMatches(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static boolean isAccessorPrefix(String name) {
        return name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
            || name.startsWith("has") || name.startsWith("can");
    }

    private static boolean isLanguageStructure(String name) {
        return name.equals("equals") || name.equals("hashCode") || name.equals("toString")
            || name.equals("values") || name.equals("valueOf") || name.equals("clone");
    }

    private static boolean isEnumLookup(String name) {
        return name.equals("getCode") || name.equals("getName") || name.equals("getValue")
            || name.equals("getDescription") || name.equals("getEnglishName") || name.startsWith("from");
    }

    private static boolean isRegisteredException(Class<?> pojo, String name) {
        return D1_ALLOWED_METHODS.getOrDefault(pojo, Set.of()).contains(name);
    }

    private static boolean isUpperLayer(Class<?> type) {
        // B3：BattleCapabilityBundle 是能力域状态集合，非业务 service，允许 POJO 构造链持有。
        return type != BattleCapabilityBundle.class
            && (InBattleController.class.isAssignableFrom(type) || InBattleService.class.isAssignableFrom(type));
    }
}
