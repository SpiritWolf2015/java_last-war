package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PlayerRegistry;

/**
 * 阶段 B 3.3d：四接口收敛后的行为等价性验证。
 *
 * <p>覆盖 18 个方法逐字委托、{@code isPlayerObserver} 的 {@code playerGuid > 0} 条件、
 * 根对象委托到装配承载者、承载者与根对象持有同一批 L0 叶子对象、
 * {@code BattleConfigLookup} 10 个 getter 保留根对象字段（8 个 config setter 陷阱），
 * 以及源码锁。
 */
@DisplayName("阶段 B 3.3d：四接口收敛后的等价性")
class BattleLookupGatewayParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    private static final String ASSEMBLER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java";

    private static final String GATEWAY_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/"
            + "BattleLookupGatewayImpl.java";

    private static final long BATTLE_ID = 9801L;

    private UnitRegistry unitRegistry;

    private BattlePlayerRuntimeService playerRuntimeService;

    private BattleRuntimeState runtimeState;

    private BattleRuntimeContext runtimeContext;

    private RobotSkillMemory robotSkillMemory;

    private BattleLookupGatewayImpl gateway;

    @BeforeEach
    void setUp() {
        unitRegistry = mock(UnitRegistry.class);
        playerRuntimeService = mock(BattlePlayerRuntimeService.class);
        runtimeState = mock(BattleRuntimeState.class);
        runtimeContext = mock(BattleRuntimeContext.class);
        robotSkillMemory = mock(RobotSkillMemory.class);
        gateway = new BattleLookupGatewayImpl(unitRegistry, playerRuntimeService,
            new BattleRuntimeStateDao(runtimeState),
            runtimeContext, robotSkillMemory, BATTLE_ID);
    }

    @Test
    @DisplayName("BattleUnitLookup 4 方法逐字委托到 UnitRegistry")
    void unitLookupGroupDelegates() {
        gateway.getUnit(1L);
        gateway.getAllUnits();
        gateway.getSkillManager(2L);
        gateway.getStatusEffectManager(3L);

        verify(unitRegistry).getUnit(1L);
        verify(unitRegistry).getAllUnits();
        verify(unitRegistry).getSkillManager(2L);
        verify(unitRegistry).getStatusEffectManager(3L);
    }

    @Test
    @DisplayName("BattlePlayerLookup 4 方法逐字委托，getPlayerToHeroObjGuidMap 经 registry")
    void playerLookupGroupDelegates() {
        PlayerRegistry registry = mock(PlayerRegistry.class);
        Map<Long, Long> expected = Map.of(1L, 2L);
        when(playerRuntimeService.getPlayerRegistry()).thenReturn(registry);
        when(registry.getPlayerToHeroObjGuidMap()).thenReturn(expected);

        gateway.getPlayerHeroObjGuid(4L);
        gateway.resolvePlayerGuidByHeroObjGuid(5L);
        gateway.isPlayerObserver(6L);

        verify(playerRuntimeService).getPlayerHeroObjGuid(4L);
        verify(playerRuntimeService).resolvePlayerGuidByHeroObjGuid(5L);
        verify(playerRuntimeService).isPlayerObserver(6L);
        assertSame(expected, gateway.getPlayerToHeroObjGuidMap());
    }

    @Test
    @DisplayName("isPlayerObserver 保留 playerGuid > 0 条件，非正 guid 短路")
    void playerObserverGuardIsPreserved() {
        assertFalse(gateway.isPlayerObserver(0L));
        assertFalse(gateway.isPlayerObserver(-1L));
        verify(playerRuntimeService, never()).isPlayerObserver(anyLong());
    }

    @Test
    @DisplayName("BattleIdentityAccess 9 方法与机器人技能态逐字委托")
    void identityGroupDelegates() {
        BattleInfo info = mock(BattleInfo.class);
        when(runtimeState.getBattleInfo()).thenReturn(info);

        assertEquals(BATTLE_ID, gateway.getBattleId());
        assertSame(info, gateway.getBattleInfo());
        gateway.getMapId();
        gateway.getCreationTime();
        gateway.getCurrentBattleTimeMillis();
        gateway.getRandom();
        gateway.nextRandomInt(10);
        gateway.nextSummonObjGuid();
        gateway.nextUniqueEffectId();

        verify(runtimeState).getMapId();
        verify(runtimeState).getCreationTime();
        verify(runtimeState).getCurrentBattleTimeMillis();
        verify(runtimeContext).getRandom();
        verify(runtimeContext).nextRandomInt(10);
        verify(runtimeContext).nextSummonObjGuid();
        verify(runtimeContext).nextUniqueEffectId();
        assertSame(robotSkillMemory, gateway.robotSkillMemoryStore());
    }

    @Test
    @DisplayName("根对象 18 个网关方法委托到装配的承载者")
    void rootFacadeDelegatesToAssembledGateway() throws Exception {
        BattleSession session = BattleSessions.create(9802L, "Battle-9802");
        BattleLookupGatewayImpl spy = mock(BattleLookupGatewayImpl.class);
        Field field = BattleSession.class.getDeclaredField("lookupGateway");
        field.setAccessible(true);
        field.set(session, spy);
        setBundleField(session, "identity", spy);
        setBundleField(session, "unitLookup", spy);
        setBundleField(session, "robotSkillMemory", spy);
        BattlePlayerIntentLookupImpl intent = mock(BattlePlayerIntentLookupImpl.class);
        setBundleField(session, "playerIntent", intent);

        session.getCapabilityBundle().getUnit(1L);
        session.getCapabilityBundle().getPlayerHeroObjGuid(2L);
        session.getCapabilityBundle().getBattleId();
        session.getCapabilityBundle().getRandom();

        verify(spy).getUnit(1L);
        verify(intent).getPlayerHeroObjGuid(2L);
        verify(spy).getBattleId();
        verify(spy).getRandom();
    }

    @Test
    @DisplayName("承载者与根对象持有同一批 L0 叶子对象，跨战斗隔离")
    void gatewaySharesSameLeafObjectsWithRoot() throws Exception {
        BattleSession first = BattleSessions.create(9803L, "Battle-9803");
        BattleSession second = BattleSessions.create(9804L, "Battle-9804");

        for (String name : new String[]{"unitRegistry", "playerRuntimeService",
            "runtimeContext", "robotSkillMemory"}) {
            Object rootValue = rootField(first, name);
            Object gatewayValue = gatewayField(first, name);
            assertNotNull(rootValue, name + " SHALL 由装配器注入根对象");
            assertSame(rootValue, gatewayValue, name + " SHALL 与承载者持有同一实例");
            assertTrue(rootValue != rootField(second, name), name + " SHALL NOT 跨战斗共享");
        }
        Object rootState = rootField(first, "runtimeState");
        assertSame(rootState, gatewayRuntimeState(first),
            "运行态 SHALL 与承载者 dao 持有同一实例");
        assertTrue(gatewayRuntimeState(first) != gatewayRuntimeState(second),
            "运行态 SHALL NOT 跨战斗共享");
    }

    @Test
    @DisplayName("BattleConfigLookup 10 个 getter 委托承载者（B1 配置能力迁移，注入等价性）")
    void configGettersStayInRoot() throws IOException {
        String source = Files.readString(repoRoot().resolve(BUNDLE_REL), StandardCharsets.UTF_8);

        assertTrue(source.contains("return configLookup.getUnitConfig();"));
        assertTrue(source.contains("return configLookup.getSkillConfig();"));
        assertTrue(source.contains("return configLookup.getMapBaseConfig();"));
        assertFalse(source.contains("return unitConfig;"),
            "B1 后根对象 SHALL NOT 再持有配置字段，全部委托给 BattleConfigLookupImpl");

        BattleComponent component =
            BattleSessions.createComponent(9805L, "Battle-9805", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        UnitConfigManager injected = mock(UnitConfigManager.class);
        component.configLookupImpl().setUnitConfig(injected);
        assertSame(injected, session.getCapabilityBundle().getUnitConfig(),
            "config getter SHALL 返回 setter 注入实例，避免 8 个 config setter 陷阱");
    }

    @Test
    @DisplayName("源码锁：18 个方法体只剩委托，承载者与装配器接线正确")
    void sourceLockFacadeOnlyDelegates() throws IOException {
        Path root = repoRoot();
        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        String assembler = Files.readString(root.resolve(ASSEMBLER_REL), StandardCharsets.UTF_8);
        String gatewaySource = Files.readString(root.resolve(GATEWAY_REL), StandardCharsets.UTF_8);

        assertEquals(0, count(session, "lookupGateway."),
            "B3：根对象 SHALL NOT 再持契约委托方法");
        assertTrue(Files.readString(root.resolve(BUNDLE_REL), StandardCharsets.UTF_8)
            .contains("return identity.getBattleInfo();"),
            "B3：18 个能力方法 SHALL 由能力域集合委托到身份承载者");
        assertTrue(session.contains("private BattleLookupGatewayImpl lookupGateway;"));
        assertTrue(session.contains("this.lookupGateway = assembler.lookupGateway;"));
        assertTrue(Files.readString(root.resolve(BUNDLE_REL), StandardCharsets.UTF_8)
            .contains("return configLookup.getUnitConfig();"),
            "B3：10 个 config getter SHALL 由能力域集合委托给 BattleConfigLookupImpl");

        assertEquals(18, count(gatewaySource, "    @Override"));
        assertTrue(gatewaySource.contains("implements BattleUnitLookup, BattlePlayerLookup,"));
        assertTrue(gatewaySource.contains("BattleRobotSkillMemoryAccess, InBattleController"));
        assertTrue(gatewaySource.contains("playerGuid > 0 &&"),
            "isPlayerObserver 条件 SHALL 随方法体迁到承载者");

        assertTrue(assembler.contains("public BattleLookupGatewayImpl lookupGateway;"));
        assertTrue(assembler.contains("BattleLookupGatewayImpl lookupGateway,"));
        assertTrue(assembler.contains("this.lookupGateway = lookupGateway;"));
    }

    /** B3：反射注入能力域集合字段。 */
    private static void setBundleField(BattleSession session, String name, Object value) throws Exception {
        Field f = BattleCapabilityBundle.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(session.getCapabilityBundle(), value);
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

    /** 反射读取根对象的私有字段。 */
    private static Object rootField(BattleSession session, String name) throws Exception {
        Field field = BattleSession.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(session);
    }

    /** 反射读取承载者 dao 内的运行态 pojo。 */
    private static Object gatewayRuntimeState(BattleSession session) throws Exception {
        Field holder = BattleSession.class.getDeclaredField("lookupGateway");
        holder.setAccessible(true);
        Object gateway = holder.get(session);
        Field dao = BattleLookupGatewayImpl.class.getDeclaredField("stateDao");
        dao.setAccessible(true);
        Object stateDao = dao.get(gateway);
        Field state = stateDao.getClass().getDeclaredField("state");
        state.setAccessible(true);
        return state.get(stateDao);
    }

    /** 反射读取承载者的私有叶子字段。 */
    private static Object gatewayField(BattleSession session, String name) throws Exception {
        Field holder = BattleSession.class.getDeclaredField("lookupGateway");
        holder.setAccessible(true);
        Object gateway = holder.get(session);
        Field field = BattleLookupGatewayImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(gateway);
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
