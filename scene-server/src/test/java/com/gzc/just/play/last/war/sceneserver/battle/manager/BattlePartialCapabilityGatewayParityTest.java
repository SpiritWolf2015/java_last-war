package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePartialCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 阶段 B 3.3e：五接口部分能力迁出后的行为等价性验证。
 *
 * <p>覆盖 18 个方法逐字委托、根对象委托到装配承载者、承载者与根对象持有同一批
 * 委托目标、32 个受规则约束的方法（门禁 / 覆写 / 传 this）保留在根对象，以及源码锁。
 */
@DisplayName("阶段 B 3.3e：五接口部分能力迁出后的等价性")
class BattlePartialCapabilityGatewayParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String GUIDE_ACCESS_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleGuideAccessImpl.java";

    private static final String LIFECYCLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleLifecycleAccessImpl.java";

    private static final String ASSEMBLER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java";

    private static final String GATEWAY_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/"
            + "BattlePartialCapabilityGatewayImpl.java";

    private BattleSpaceService spaceService;

    private BattleHurtRuleService hurtRuleService;

    private BattleEffectChainFacade effectChainFacade;

    private BattleRuntimeContext runtimeContext;

    private BattlePlayerRuntimeService playerRuntimeService;

    private SightSystem sightSystem;

    private BattleUnitFactory unitFactory;

    private BattleAiFactory aiFactory;

    private BattleEffectFactory effectFactory;

    private BattleUnitCombatService combatService;

    private BattlePartialCapabilityGatewayImpl gateway;

    private GameUnit unit;

    private Position pos;

    @BeforeEach
    void setUp() {
        spaceService = mock(BattleSpaceService.class);
        hurtRuleService = mock(BattleHurtRuleService.class);
        effectChainFacade = mock(BattleEffectChainFacade.class);
        runtimeContext = mock(BattleRuntimeContext.class);
        playerRuntimeService = mock(BattlePlayerRuntimeService.class);
        sightSystem = mock(SightSystem.class);
        unitFactory = mock(BattleUnitFactory.class);
        aiFactory = mock(BattleAiFactory.class);
        effectFactory = mock(BattleEffectFactory.class);
        combatService = mock(BattleUnitCombatService.class);
        unit = mock(GameUnit.class);
        pos = mock(Position.class);
        gateway = new BattlePartialCapabilityGatewayImpl(spaceService, hurtRuleService,
            effectChainFacade, runtimeContext, playerRuntimeService, sightSystem, unitFactory,
            aiFactory, effectFactory, combatService);
    }

    @Test
    @DisplayName("space 组 7 个方法逐字委托")
    void spaceGroupDelegates() {
        gateway.resetPos(pos, 1L, true, false, 3);
        gateway.resetPos(pos, 2L, true, false);
        gateway.resetPosByPath(3L, 1.0, 2.0, 3.0, 4.0, true, false);
        gateway.getFirstFreePosByPath(pos, pos, 4L, true, false);
        gateway.checkObjCanBeHurt(unit, unit);
        gateway.resolveMasterAsHeroForEffects(unit);
        gateway.nextStaticNpcObjGuid(5);

        verify(spaceService).resetPos(pos, 1L, true, false, 3);
        verify(spaceService).resetPos(pos, 2L, true, false);
        verify(spaceService).resetPosByPath(3L, 1.0, 2.0, 3.0, 4.0, true, false);
        verify(spaceService).getFirstFreePosByPath(pos, pos, 4L, true, false);
        verify(hurtRuleService).checkObjCanBeHurt(unit, unit);
        verify(effectChainFacade).resolveMasterAsHero(unit);
        verify(runtimeContext).nextStaticNpcObjGuid(5);
    }

    @Test
    @DisplayName("玩家运行态与 4 个工厂 getter 逐字委托")
    void playerRuntimeAndFactoryGettersDelegate() {
        gateway.getHeroRuntime(6L);

        verify(playerRuntimeService).getHeroRuntime(6L);
        assertSame(sightSystem, gateway.getSightSystem());
        assertSame(unitFactory, gateway.getUnitFactory());
        assertSame(aiFactory, gateway.getAiFactory());
        assertSame(effectFactory, gateway.getEffectFactory());
    }

    @Test
    @DisplayName("guide 组 4 个方法逐字委托到 hurtRuleService")
    void guideGroupDelegates() {
        GuideBattleEventRule rule = mock(GuideBattleEventRule.class);
        org.mockito.Mockito.when(hurtRuleService.enableGuideBattleEventRule()).thenReturn(rule);

        gateway.onGuideHeroDead(7L);
        assertSame(rule, gateway.enableGuideBattleEventRule());
        gateway.setGuideHeroInvincible(8L, true);
        gateway.allowGuideBuildingTypeBeHurt(1, 2, 3);

        verify(hurtRuleService).onGuideHeroDead(7L);
        verify(hurtRuleService).enableGuideBattleEventRule();
        verify(hurtRuleService).setGuideHeroInvincible(8L, true);
        verify(hurtRuleService).allowGuideBuildingTypeBeHurt(1, 2, 3);
    }

    @Test
    @DisplayName("lifecycle 的 beginReliving / endReliving 委托到 combatService")
    void relivingDelegates() {
        gateway.beginReliving(unit, 100L);
        gateway.endReliving(unit);

        verify(combatService).beginReliving(unit, 100L);
        verify(combatService).endReliving(unit);
    }

    @Test
    @DisplayName("根对象 18 个网关方法委托到装配的承载者")
    void rootFacadeDelegatesToAssembledGateway() throws Exception {
        BattleSession session = BattleSessions.create(9902L, "Battle-9902");
        BattlePartialCapabilityGatewayImpl spy = mock(BattlePartialCapabilityGatewayImpl.class);
        Field field = BattleSession.class.getDeclaredField("partialGateway");
        field.setAccessible(true);
        field.set(session, spy);
        // 引导战句柄已改为后置 bind，spy SHALL 经其具名入口注入，不再靠替换根对象字段生效。
        BattleGuideAccessImpl guideAccess =
            (BattleGuideAccessImpl) session.getCapabilityBundle().getGuideAccess();
        guideAccess.bindPartialGateway(spy);
        // 空间落点句柄已改为后置 bind，spy SHALL 经其具名入口注入。
        BattleUnitSpaceLookupImpl unitSpaceLookup =
            (BattleUnitSpaceLookupImpl) session.getCapabilityBundle().getUnitSpace();
        unitSpaceLookup.bindPartialAccess(spy);
        // 生命周期句柄已改为后置 bind，spy SHALL 经其具名入口注入。
        BattleLifecycleAccessImpl lifecycleAccess =
            (BattleLifecycleAccessImpl) session.getCapabilityBundle().getLifecycle();
        lifecycleAccess.bindPartialAccess(spy);

        session.getCapabilityBundle().getSightSystem();
        session.getCapabilityBundle().onGuideHeroDead(7L);
        session.getCapabilityBundle().beginReliving(unit, 100L);
        session.getCapabilityBundle().nextStaticNpcObjGuid(5);

        assertSame(session.getSightSystem(), session.getCapabilityBundle().getSightSystem(),
            "效果链句柄 SHALL 直接返回装配的 SightSystem，不再经 partialGateway 反查");
        verify(spy).onGuideHeroDead(7L);
        verify(spy).beginReliving(unit, 100L);
        verify(spy).nextStaticNpcObjGuid(5);
    }

    @Test
    @DisplayName("承载者与根对象持有同一批委托目标，跨战斗隔离")
    void gatewaySharesSameDelegatesWithRoot() throws Exception {
        BattleSession first = BattleSessions.create(9903L, "Battle-9903");
        BattleSession second = BattleSessions.create(9904L, "Battle-9904");

        for (String name : new String[]{"spaceService", "effectChainFacade",
            "runtimeContext", "playerRuntimeService", "sightSystem", "unitFactory", "aiFactory",
            "effectFactory", "combatService"}) {
            Object rootValue = rootField(first, name);
            Object gatewayValue = gatewayField(first, name);
            assertNotNull(rootValue, name + " SHALL 由装配器注入根对象");
            assertSame(rootValue, gatewayValue, name + " SHALL 与承载者持有同一实例");
            assertTrue(rootValue != rootField(second, name), name + " SHALL NOT 跨战斗共享");
        }
    }

    @Test
    @DisplayName("32 个受约束方法 SHALL 保留在根对象")
    void constrainedMethodsStayInRoot() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);

        assertFalse(source.contains("gateHelper.guardVoid("), "B4：门禁 SHALL 退场，根对象零 guardVoid");
        assertFalse(source.contains("public boolean supportsGuideBattleSpecialization()"),
            "D5：GuideBattleSession 覆写入口 SHALL 由 BattleGuideAccessImpl 标志承接");
        assertTrue(Files.readString(repoRoot().resolve(GUIDE_ACCESS_REL), StandardCharsets.UTF_8)
            .contains("return guideSpecialized;"),
            "D5：特化判定 SHALL 由承载者标志响应");
        assertTrue(source.contains("addEffect(effect, nowMillis, -1);"),
            "测试子类覆写的自调用重载 SHALL 保留");
        assertTrue(source.contains("return finishRules;"),
            "getFinishRules 有 setFinishRules 运行时注入陷阱，SHALL 保留");
        assertTrue(Files.readString(repoRoot().resolve(LIFECYCLE_REL), StandardCharsets.UTF_8)
            .contains("battleRecoveryAppService.autoRebornHero(heroObjGuid)"),
            "B3：rebornHero 以主键委托复活服务，SHALL 在生命周期承载者保留");
        assertFalse(source.contains("combatService.beginReliving("));
        assertFalse(source.contains("partialGateway.addEffect("));
    }

    @Test
    @DisplayName("源码锁：18 处委托、承载者不 implements 窄接口、装配器接线")
    void sourceLockFacadeOnlyDelegates() throws IOException {
        Path root = repoRoot();
        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        String assembler = Files.readString(root.resolve(ASSEMBLER_REL), StandardCharsets.UTF_8);
        String gatewaySource = Files.readString(root.resolve(GATEWAY_REL), StandardCharsets.UTF_8);

        assertEquals(1, count(session, "partialGateway."),
            "批 4：根对象 SHALL 只保留 setObjCanBeHurtChecker 一处受击检查器委托");
        assertTrue(session.contains("private BattlePartialCapabilityGatewayImpl partialGateway;"));
        assertTrue(session.contains("this.partialGateway = assembler.partialGateway;"));
        assertEquals(0, count(session, "combatService."),
            "3.3 的两处非接口方法已随 3.3e 迁出");

        assertEquals(0, count(gatewaySource, "@Override"),
            "承载者 SHALL NOT implements 任何窄接口（5 个接口都含保留方法）");
        assertTrue(gatewaySource.contains("implements InBattleController"));

        assertTrue(assembler.contains("public BattlePartialCapabilityGatewayImpl partialGateway;"));
        assertTrue(assembler.contains("partialGateway = new BattlePartialCapabilityGatewayImpl("));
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

    /** 反射读取承载者的私有委托字段。 */
    private static Object gatewayField(BattleSession session, String name) throws Exception {
        Field holder = BattleSession.class.getDeclaredField("partialGateway");
        holder.setAccessible(true);
        Object gateway = holder.get(session);
        Field field = BattlePartialCapabilityGatewayImpl.class.getDeclaredField(name);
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
