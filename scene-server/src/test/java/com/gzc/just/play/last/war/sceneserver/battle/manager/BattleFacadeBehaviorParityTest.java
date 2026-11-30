package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.protobuf.Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 阶段 B 3.4 验收：对应 spec scenario「拆分前后行为等价」（facadeBehaviorParity）。
 *
 * <p>前 5 批 ParityTest 逐批验证「承载者 → 委托目标」与「根对象 → 承载者」；本类做跨批次的
 * 总体不变量验收：① 对外契约签名集合逐字未变（14 个直接接口 + 13 个聚合父接口 + 17 个
 * 接口的方法声明数 + 每个接口方法在 {@code BattleSession} 有同签名 public 实现）；
 * ② 167 处委托全部是纯转发语句，线程门禁与委托互斥；③ 端到端经根对象 facade 的返回值、
 * 参数、异常路径、广播调用顺序逐字保持；④ 5 个承载者装配完整且战斗作用域隔离。
 */
@DisplayName("阶段 B 3.4：facadeBehaviorParity 拆分前后行为等价（跨批验收）")
class BattleFacadeBehaviorParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    /** {@code BattleSession} 直接 implements 的 14 个窄接口（含聚合契约 BattleContextView）。 */
    private static final Set<String> DIRECT_INTERFACES = Set.of(
        "BattleUnitLookup", "BattlePlayerLookup", "BattleOutboundGateway", "BattleContextView",
        "BattleConfigLookup", "BattleNotifyGateway", "BattleUnitSpaceLookup", "BattlePlayerIntentLookup",
        "BattleEffectChainAccess", "BattleIdentityAccess", "BattleMessageGateway", "BattleGuideAccess",
        "BattleLifecycleAccess", "BattleRobotSkillMemoryAccess");

    /** {@code BattleContextView} 聚合的 13 个父接口。 */
    private static final Set<String> VIEW_PARENTS = Set.of(
        "BattleConfigLookup", "BattleNotifyGateway", "BattleUnitSpaceLookup", "BattlePlayerIntentLookup",
        "BattleEffectChainAccess", "BattleIdentityAccess", "BattleMessageGateway", "BattleGuideAccess",
        "BattleLifecycleAccess", "BattleCombatAccess", "BattleMovementAccess",
        "BattleUnitBehaviorAccess", "BattleRobotSkillMemoryAccess");

    /** 17 个接口各自声明的方法数：锁定「方法集合逐字未变」，防止擅自增删或改签名。 */
    private static final Map<String, Integer> DECLARED_METHOD_COUNTS = Map.ofEntries(
        Map.entry("BattleCombatAccess", 43),
        Map.entry("BattleConfigLookup", 10),
        Map.entry("BattleContextView", 0),
        Map.entry("BattleEffectChainAccess", 15),
        Map.entry("BattleGuideAccess", 7),
        Map.entry("BattleIdentityAccess", 9),
        Map.entry("BattleLifecycleAccess", 9),
        Map.entry("BattleMessageGateway", 2),
        Map.entry("BattleMovementAccess", 12),
        Map.entry("BattleNotifyGateway", 18),
        Map.entry("BattleOutboundGateway", 20),
        Map.entry("BattlePlayerIntentLookup", 8),
        Map.entry("BattlePlayerLookup", 4),
        Map.entry("BattleRobotSkillMemoryAccess", 1),
        Map.entry("BattleUnitBehaviorAccess", 39),
        Map.entry("BattleUnitLookup", 4),
        Map.entry("BattleUnitSpaceLookup", 12));

    /** 5 个承载者字段名 → 根对象里对应的单行委托次数（阶段 B 第一批至 3.3e 汇总）。 */
    private static final Map<String, Integer> GATEWAY_DELEGATION_COUNTS = Map.of(
        "messageGateway", 3,
        "notifyGateway", 34,
        "unitCapabilityGateway", 94,
        "lookupGateway", 18,
        "partialGateway", 18);

    private static final String[] GATEWAY_FIELDS = {
        "messageGateway", "notifyGateway", "unitCapabilityGateway", "lookupGateway", "partialGateway"};

    /** 委托调用识别：承载者字段.方法( 形态。 */
    private static final Pattern DELEG_CALL = Pattern.compile("\\b\\w+Gateway\\.\\w+\\(");

    /** 纯转发语句：可选 return + 单行委托调用 + 分号，不含其它实现体。 */
    private static final Pattern PURE_DELEG =
        Pattern.compile("^(?:return )?\\w+Gateway\\.\\w+\\(.*\\);$");

    @Test
    @DisplayName("facadeBehaviorParity：14 个直接接口与 13 个聚合父接口集合逐字未变")
    void facadeBehaviorParity_contractInterfaceSetUnchanged() {
        Set<String> actual = new HashSet<>();
        for (Class<?> iface : BattleSession.class.getInterfaces()) {
            actual.add(iface.getSimpleName());
        }
        assertEquals(DIRECT_INTERFACES, actual,
            "BattleSession 直接实现的窄接口集合 SHALL 逐字保持，调用方零改动");

        Set<String> parents = new HashSet<>();
        for (Class<?> iface : BattleContextView.class.getInterfaces()) {
            parents.add(iface.getSimpleName());
        }
        assertEquals(VIEW_PARENTS, parents, "BattleContextView 聚合的 13 个窄接口 SHALL 逐字保持");
        assertTrue(BattleContextView.class.isAssignableFrom(BattleSession.class),
            "BattleSession SHALL 仍是聚合契约的实现者");
    }

    @Test
    @DisplayName("facadeBehaviorParity：每个接口方法在 BattleSession 有同签名 public 实现")
    void facadeBehaviorParity_everyInterfaceMethodExposedWithSameSignature() throws Exception {
        Deque<Class<?>> queue = new ArrayDeque<>(Arrays.asList(BattleSession.class.getInterfaces()));
        Set<Class<?>> seen = new HashSet<>();
        List<Class<?>> all = new ArrayList<>();
        while (!queue.isEmpty()) {
            Class<?> iface = queue.poll();
            if (seen.add(iface)) {
                all.add(iface);
                queue.addAll(Arrays.asList(iface.getInterfaces()));
            }
        }

        int checked = 0;
        for (Class<?> iface : all) {
            Integer expected = DECLARED_METHOD_COUNTS.get(iface.getSimpleName());
            assertNotNull(expected, "接口 " + iface.getSimpleName() + " SHALL 在签名清单里登记");
            Method[] declared = iface.getDeclaredMethods();
            assertEquals(expected.intValue(), declared.length,
                iface.getSimpleName() + " 方法集合 SHALL 逐字未变");
            for (Method method : declared) {
                Method impl = BattleSession.class.getMethod(method.getName(), method.getParameterTypes());
                assertEquals(method.getReturnType(), impl.getReturnType(),
                    iface.getSimpleName() + "." + method.getName() + " 返回类型 SHALL 逐字保持");
                checked++;
            }
        }
        assertEquals(17, all.size(), "14 个直接接口 + 3 个经聚合契约引入的接口 SHALL 全部覆盖");
        assertEquals(213, checked, "17 个接口声明的方法总数 SHALL 逐字未变");
    }

    @Test
    @DisplayName("facadeBehaviorParity：167 处委托全部是纯转发语句，无实现体残留")
    void facadeBehaviorParity_allDelegationsAreSingleForwardingStatements() throws IOException {
        String source = readSession();
        List<String> statements = statements(source);
        int delegations = 0;
        for (String statement : statements) {
            if (DELEG_CALL.matcher(statement).find()) {
                delegations++;
                assertTrue(PURE_DELEG.matcher(statement).matches(),
                    "委托语句 SHALL 是单行转发，不含实现体: " + statement);
                assertFalse(statement.contains("gateHelper."),
                    "委托语句 SHALL NOT 混有线程门禁: " + statement);
                assertFalse(statement.contains("LOGGER."),
                    "委托语句 SHALL NOT 混有日志等实现体: " + statement);
            }
        }
        assertEquals(167, delegations, "5 个承载者的委托汇总 SHALL 逐字保持");
        for (Map.Entry<String, Integer> entry : GATEWAY_DELEGATION_COUNTS.entrySet()) {
            assertEquals(entry.getValue().intValue(), count(source, entry.getKey() + "."),
                entry.getKey() + " 委托次数 SHALL 逐字保持");
        }
    }

    @Test
    @DisplayName("facadeBehaviorParity：线程门禁方法与委托互斥，门禁实现体仍在根对象")
    void facadeBehaviorParity_gateAndDelegationAreDisjoint() throws IOException {
        String source = readSession();
        for (String line : source.split("\\R")) {
            if (line.contains("guardVoid(")) {
                assertFalse(DELEG_CALL.matcher(line).find(),
                    "线程门禁方法 SHALL NOT 同时委托到承载者: " + line.trim());
            }
        }
        assertEquals(28, count(source, "gateHelper.guardVoid("),
            "11 处线程门禁（28 个 guardVoid 调用）SHALL 由 facade 收口");
        assertEquals(33, count(source, "gateHelper."), "线程门禁 helper 调用总数 SHALL 逐字保持");
        assertTrue(source.contains("new SetPlayerIsAiCommand("), "门禁命令构造 SHALL 保留在根对象");
        assertTrue(source.contains("new AddEffectCommand("), "门禁命令构造 SHALL 保留在根对象");
        assertTrue(source.contains("return finishRules;"),
            "getFinishRules 因运行时 setter 注入陷阱 SHALL 保留在根对象");
    }

    @Test
    @DisplayName("facadeBehaviorParity：返回值与参数经根对象 facade 逐字透传")
    void facadeBehaviorParity_returnValueAndArgumentsPassedThroughFacade() throws Exception {
        BattleSession session = BattleSessions.create(9401L, "Battle-9401");

        BattleLookupGatewayImpl lookup = mock(BattleLookupGatewayImpl.class);
        BattleInfo info = mock(BattleInfo.class);
        when(lookup.getBattleInfo()).thenReturn(info);
        when(lookup.getBattleId()).thenReturn(12345L);
        setGateway(session, "lookupGateway", lookup);
        assertSame(info, session.getBattleInfo(), "引用返回值 SHALL 逐字透传，无协议变化");
        assertEquals(12345L, session.getBattleId(), "基本类型返回值 SHALL 逐字透传，无数值变化");

        BattleNotifyGatewayImpl notify = mock(BattleNotifyGatewayImpl.class);
        setGateway(session, "notifyGateway", notify);
        Message msg = mock(Message.class);
        session.sendMsgToAllWatcher(9L, msg, 4321);
        verify(notify).sendMsgToAllWatcher(9L, msg, 4321);

        BattleUnitCapabilityGatewayImpl capability = mock(BattleUnitCapabilityGatewayImpl.class);
        GameUnit unit = mock(GameUnit.class);
        when(capability.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L))
            .thenReturn(42);
        setGateway(session, "unitCapabilityGateway", capability);
        assertEquals(42,
            session.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L),
            "跨承载者的 int 返回值 SHALL 逐字透传");
        verify(capability).takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L);
    }

    @Test
    @DisplayName("facadeBehaviorParity：异常路径不因 facade 转发而被吞掉或替换")
    void facadeBehaviorParity_exceptionPathNotAlteredByFacade() throws Exception {
        BattleSession session = BattleSessions.create(9402L, "Battle-9402");
        BattleLookupGatewayImpl lookup = mock(BattleLookupGatewayImpl.class);
        IllegalStateException boom = new IllegalStateException("delegation boom");
        when(lookup.getUnit(7L)).thenThrow(boom);
        setGateway(session, "lookupGateway", lookup);

        IllegalStateException thrown =
            assertThrows(IllegalStateException.class, () -> session.getUnit(7L));
        assertSame(boom, thrown,
            "facade SHALL 只做转发，SHALL NOT 新增 try/catch 改变异常路径");
    }

    @Test
    @DisplayName("facadeBehaviorParity：双 system 状态快照广播顺序经 facade 不变")
    void facadeBehaviorParity_broadcastOrderUnchangedThroughFacade() throws Exception {
        BattleSession session = BattleSessions.create(9403L, "Battle-9403");
        SightSystem sightSystem = mock(SightSystem.class);
        BattleNotifyService notifyService = mock(BattleNotifyService.class);
        ActionStateSyncSystem actionSystem = mock(ActionStateSyncSystem.class);
        SkillStateSyncSystem skillSystem = mock(SkillStateSyncSystem.class);
        BattleUnitEventBridgeService bridge = mock(BattleUnitEventBridgeService.class);
        BattleOutbound outbound = mock(BattleOutbound.class);
        BattleUnicastOutbound unicast = mock(BattleUnicastOutbound.class);
        BattleNotifyGatewayImpl gateway = new BattleNotifyGatewayImpl(sightSystem, notifyService,
            actionSystem, skillSystem, bridge, outbound, unicast);
        setGateway(session, "notifyGateway", gateway);

        GameUnit unit = mock(GameUnit.class);
        session.sendStateSnapshotToWatcher(5L, unit);

        InOrder order = inOrder(actionSystem, skillSystem);
        order.verify(actionSystem).sendStateSnapshotToWatcher(5L, unit);
        order.verify(skillSystem).sendStateSnapshotToWatcher(5L, unit);
    }

    @Test
    @DisplayName("facadeBehaviorParity：5 个承载者装配完整且按战斗作用域隔离")
    void facadeBehaviorParity_allGatewaysAssembledAndBattleScoped() throws Exception {
        BattleSession first = BattleSessions.create(9404L, "Battle-9404");
        BattleSession second = BattleSessions.create(9405L, "Battle-9405");
        for (String name : GATEWAY_FIELDS) {
            Object holder = getGateway(first, name);
            assertNotNull(holder, name + " SHALL 由 BattleAssembler 注入");
            assertSame(holder, getGateway(first, name), "同场重复取 SHALL 返回同一承载者");
            assertNotSame(holder, getGateway(second, name), name + " SHALL NOT 跨战斗共享");
        }
    }

    /** 读取 BattleSession 源码文本。 */
    private static String readSession() throws IOException {
        return Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
    }

    /**
     * 把源码按语句切分：跳过注释 / 注解 / 空行，把折行的续行累积到分号或大括号结尾。
     * 委托语句跨行折行（120 行宽）时仍能合并为一条完整语句再判定。
     */
    private static List<String> statements(String source) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String raw : source.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("*")
                || line.startsWith("/*") || line.startsWith("@")) {
                continue;
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(line);
            if (line.endsWith(";") || line.endsWith("{") || line.endsWith("}")) {
                result.add(current.toString());
                current.setLength(0);
            }
        }
        return result;
    }

    /** 反射注入承载者到根对象私有字段。 */
    private static void setGateway(BattleSession session, String name, Object value) throws Exception {
        Field field = BattleSession.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(session, value);
    }

    /** 反射读取根对象私有字段。 */
    private static Object getGateway(BattleSession session, String name) throws Exception {
        Field field = BattleSession.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(session);
    }

    /** 统计子串出现次数。 */
    private static int count(String source, String needle) {
        int n = 0;
        int i = 0;
        while ((i = source.indexOf(needle, i)) >= 0) {
            n++;
            i += needle.length();
        }
        return n;
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
