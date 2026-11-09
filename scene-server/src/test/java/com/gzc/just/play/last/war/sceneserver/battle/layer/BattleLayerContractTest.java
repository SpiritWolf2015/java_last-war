package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.goods.InventoryItem;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 战斗内四层契约的静态检查：层次声明唯一、依赖单向、契约不引入跨战斗共享状态。
 *
 * <p>覆盖 {@code battle-layer-contract} 与 {@code battle-layer-dao-service-declaration} 的
 * 全部 scenario。用纯 JDK 反射扫描 sceneserver 包下全部顶层类，按层次契约自动分层，
 * 不依赖 classpath 扫描库；新增战斗内类只要声明层次契约即自动纳入，SHALL NOT 手工登记。
 */
@DisplayName("战斗内四层契约：层次声明与单向依赖静态检查")
class BattleLayerContractTest {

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

    /**
     * D13 值对象原语：基于自身字段的纯值计算、返回新对象的复制与等价字段 setter 的状态刷新原语。
     *
     * <p>按类显式登记，与 {@link #D1_ALLOWED_METHODS} 并列但互不影响；D1 名单及其注释口径保持不变。
     * 本名单 SHALL NOT 用于放行控制流 / 跨对象协作 / 时间 / IO 等业务逻辑方法。
     * 语言结构（record 组件访问器、枚举静态工厂）按结构通用判定，不在此登记。
     */
    private static final Map<Class<?>, Set<String>> VALUE_OBJECT_PRIMITIVES = Map.of(
        Vector3.class, Set.of(
            // D13 纯值计算：返回新对象或标量，不修改自身
            "add", "subtract", "dot", "cross", "scale", "multiply", "normalized", "length", "angleTo",
            // D13 状态刷新原语：原地归一化自身字段，等价向量值的 setter
            "normalize"),
        Position.class, Set.of(
            // D13 纯值计算：基于自身坐标求距离与方向
            "distance", "directionTo"),
        InventoryItem.class, Set.of(
            // D13 对象复制：返回新实例，不修改自身
            "clone"),
        AttributeModifier.class, Set.of(
            // D13 状态刷新原语：deactivate 等价 active 字段的 setter；update 按传入时间判定并刷新 active
            "update", "deactivate"),
        AttributeValue.class, Set.of(
            // D13 状态刷新原语：add* 等价修正值字段的累加 setter
            "addModificationValue", "addPercentModification",
            // D13 对象复制：返回新实例，不修改自身
            "clone"),
        PassiveSkillConfig.class, Set.of(
            // D13 容器 add 原语：等价于集合字段的 add 访问器
            "addTriggerType", "addPassiveEffect"),
        PassiveEffectConfig.class, Set.of(
            // D13 纯值计算：基于自身字段的千分比钳制
            "clampPermille"));

    /**
     * 允许保留的静态字段：进程级无状态用途，不承载战斗运行态，按类与字段名显式登记。
     *
     * <p>唯一项为告警节流开关；确属跨战斗共享状态的静态字段 SHALL NOT 登记在此。
     * 每项 SHALL 在目标类确有声明，由 fourLayerClassesHoldNoCrossBattleState 校验。
     */
    private static final Map<Class<?>, Set<String>> ALLOWED_STATIC_STATE = Map.of(
        DamageCalculator.class, Set.of("LEGACY_DAMAGE_API_WARNED"));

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
    private static final Map<Class<?>, Set<String>> KNOWN_POJO_BUSINESS_METHODS = Map.of(
        GameUnit.class, Set.of(
            "getImpactType", "getImpactGroupId", "canCollideWith", "setSummonTotalLife",
            "getSummonRestLifeTimeMs", "getRecentHeroAttackerObjGuidsForRobotAi",
            "getRecentAttackerObjGuidsForAssist", "getShieldValue", "hasShield",
            "isStunned", "isSilenced", "isRooted", "isBlinded", "isDisarmed"),
        Hero.class, Set.of(
            "getGoodsNotifyCountAt", "setGoodsSlot", "setCurrentFuryValue", "setFuryState"),
        NPC.class, Set.of(
            "getWmBornPos", "setWmBornPos", "getOccupyPath", "getDropGold", "getDropExp"),
        GameObject.class, Set.of("setPosition"),
        GameObjectCamp.class, Set.of("isEnemy"),
        AttributeModifier.class, Set.of("isExpired", "getRemainingDuration"),
        DefaultHatePolicy.class, Set.of("getHateLevel"));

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
        BattleSeed first = new BattleSeed(101L, "Battle-A", 112L, BattleInfo.BattleType.MATCH, null, null);
        BattleSeed second = new BattleSeed(202L, "Battle-B", 112L, BattleInfo.BattleType.GUIDE1, null, null);
        assertEquals(101L, first.getBattleId());
        assertEquals(202L, second.getBattleId());
        assertFalse(first.getBattleType() == second.getBattleType());

        BattleInfo firstBattle = new BattleInfo();
        BattleInfo secondBattle = new BattleInfo();
        firstBattle.setBattleId(101L);
        firstBattle.setStatus(BattleState.IN_PROGRESS);
        secondBattle.setBattleId(202L);
        secondBattle.setStatus(BattleState.LOADING);
        assertEquals(101L, firstBattle.getBattleId());
        assertEquals(202L, secondBattle.getBattleId());
        assertEquals(BattleState.IN_PROGRESS, firstBattle.getStatus());
        assertEquals(BattleState.LOADING, secondBattle.getStatus());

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

    @Test
    @DisplayName("D13 值对象原语在对应类确有声明，且不与前缀白名单重复")
    void valueObjectPrimitivesAreDeclaredAndNonRedundant() {
        assertFalse(VALUE_OBJECT_PRIMITIVES.isEmpty(), "值对象原语清单不应为空");
        for (Map.Entry<Class<?>, Set<String>> entry : VALUE_OBJECT_PRIMITIVES.entrySet()) {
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
        return time || sync || writeInRead || control >= 6 || nonAccessorName;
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
        return D1_ALLOWED_METHODS.getOrDefault(pojo, Set.of()).contains(name)
            || VALUE_OBJECT_PRIMITIVES.getOrDefault(pojo, Set.of()).contains(name);
    }

    private static boolean isUpperLayer(Class<?> type) {
        return InBattleController.class.isAssignableFrom(type) || InBattleService.class.isAssignableFrom(type);
    }
}
