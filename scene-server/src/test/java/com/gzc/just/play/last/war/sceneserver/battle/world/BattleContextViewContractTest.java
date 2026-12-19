package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 战斗能力视图契约的结构守卫。
 *
 * <p>用反射比对聚合契约与 13 个能力域窄接口的方法签名，锁住 2.1 / 2.2 与消息网关拆分的结构成果：
 * 方法不丢失、不重复声明、调用方只需依赖窄接口。
 */
@DisplayName("BattleCapabilityBundle 能力域契约")
class BattleContextViewContractTest {

    private static final List<Class<?>> CAPABILITY_INTERFACES = List.of(
        BattleConfigLookup.class, BattleNotifyGateway.class, BattleUnitSpaceLookup.class,
        BattlePlayerIntentLookup.class, BattleEffectChainAccess.class, BattleIdentityAccess.class,
        BattleMessageGateway.class, BattleGuideAccess.class, BattleLifecycleAccess.class,
        BattleCombatAccess.class, BattleMovementAccess.class,
        BattleUnitBehaviorAccess.class,
        BattleRobotSkillMemoryAccess.class);

    private static final List<Class<?>> PARENT_CONTRACTS = List.of(
        BattleUnitLookup.class, BattlePlayerLookup.class, BattleOutboundGateway.class,
        BattleCommandAccess.class);

    @Test
    @DisplayName("v3：能力域窄接口 SHALL 由 BattleCapabilityBundle 实现，根对象零声明")
    void battleSessionShouldImplementAllCapabilityInterfaces() {
        for (Class<?> iface : CAPABILITY_INTERFACES) {
            assertTrue(iface.isAssignableFrom(BattleCapabilityBundle.class),
                iface.getSimpleName() + " 应由 BattleCapabilityBundle 实现");
            assertFalse(iface.isAssignableFrom(BattleSession.class),
                iface.getSimpleName() + " SHALL NOT 再由 BattleSession 实现");
        }
        assertEquals(0, BattleSession.class.getInterfaces().length,
            "v3 声明层断链：BattleSession SHALL NOT implements 任何能力接口");
    }

    @Test
    @DisplayName("13 个窄接口并上 3 个父契约 SHALL 覆盖聚合契约的全部方法")
    void capabilityInterfacesShouldCoverWholeContext() {
        Set<String> provided = new LinkedHashSet<>();
        for (Class<?> iface : CAPABILITY_INTERFACES) {
            provided.addAll(allSignatures(iface));
        }
        for (Class<?> parent : PARENT_CONTRACTS) {
            provided.addAll(allSignatures(parent));
        }
        Set<String> missing = new LinkedHashSet<>(provided);
        missing.removeAll(allSignatures(BattleCapabilityBundle.class));
        assertTrue(missing.isEmpty(), "B3：能力域集合 SHALL 覆盖全部窄接口方法: " + missing);
    }

    @Test
    @DisplayName("聚合契约自有声明 SHALL 全部归属于某个能力域窄接口")
    void contextDeclaredMethodsShouldBelongToCapabilityInterfaces() {
        Set<String> capabilityDeclared = new LinkedHashSet<>();
        for (Class<?> iface : CAPABILITY_INTERFACES) {
            capabilityDeclared.addAll(allSignatures(iface));
        }
        for (Class<?> parent : PARENT_CONTRACTS) {
            capabilityDeclared.addAll(allSignatures(parent));
        }
        Set<String> orphan = new LinkedHashSet<>(declaredSignatures(BattleCapabilityBundle.class));
        orphan.removeAll(capabilityDeclared);
        orphan.removeAll(Set.of("getCombatAccess[]", "getMovementAccess[]", "getBehaviorAccess[]",
            "getUnitLookup[]", "getUnitSpace[]", "getMessageGateway[]", "getPlayerIntent[]",
            "getIdentity[]", "getConfigLookup[]", "getRobotSkillMemory[]", "getEffectChain[]",
            "getLifecycle[]", "getNotifyGateway[]", "getOutbound[]", "getGuideAccess[]",
            "getCommandAccess[]", "getUnitTable[]",
            "bindCapabilityProvider[class com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider]",
            "bindUnitTable[class com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable]"));
        assertTrue(orphan.isEmpty(), "B4：能力域集合的委托方法 SHALL 全部来自窄接口: " + orphan);
    }

    @Test
    @DisplayName("聚合契约 SHALL NOT 重复声明 3 个父契约的方法")
    void contextShouldNotRedeclareParentMethods() {
        assertEquals(249, BattleCapabilityBundle.class.getDeclaredMethods().length,
            "B4：能力域集合 SHALL 逐字发布 229 个委托方法 + 17 个能力域 getter + 3 个能力域提供者方法，"
                + "不重复声明父契约方法");
    }

    @Test
    @DisplayName("13 个能力域窄接口之间 SHALL NOT 重复声明同一方法")
    void capabilityInterfacesShouldNotOverlapEachOther() {
        Map<String, String> owner = new HashMap<>();
        for (Class<?> iface : CAPABILITY_INTERFACES) {
            for (String signature : declaredSignatures(iface)) {
                String previous = owner.putIfAbsent(signature, iface.getSimpleName());
                assertNull(previous,
                    signature + " 同时声明在 " + previous + " 与 " + iface.getSimpleName());
            }
        }
    }

    /** 返回接口的全部 public 方法签名（含继承）。 */
    private static Set<String> allSignatures(Class<?> type) {
        return Arrays.stream(type.getMethods())
            .map(BattleContextViewContractTest::signature)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 返回接口自身声明的方法签名（不含继承）。 */
    private static Set<String> declaredSignatures(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
            .map(BattleContextViewContractTest::signature)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 方法签名 = 方法名 + 参数类型列表，用于区分重载。 */
    private static String signature(Method method) {
        return method.getName() + Arrays.toString(method.getParameterTypes());
    }
}
