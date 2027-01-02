package com.gzc.just.play.last.war.sceneserver.battle.di;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;

/**
 * 阶段 A 编译期零环验收（spec scenario「直接搬实现会产生环」 /
 * 「聚合契约不构成第二个环源」）。
 *
 * <p>编译期 0 环的直接证据是 {@code mvn -pl scene-server -am clean compile -DskipTests}
 * 成功：Dagger 在注解处理阶段构建整张 BattleComponent 图，任何环都会以
 * {@code [Dagger/DependencyCycle]} 让构建失败。本测试额外提供两道守卫：
 * 运行时断言图能构建且 L0 底座跨场隔离；静态源码锁断言各 L0 provider
 * SHALL NOT 反向依赖战斗根对象或任何战斗级 service。
 *
 * <p>真红验证：给任一 {@code BattleContextModule} provider 的参数加上
 * {@code BattleSession}，编译期即报
 * {@code [Dagger/DependencyCycle] Found a dependency cycle}；同时本类的静态源码锁
 * 也会 FAIL。恢复参数后编译与测试均恢复绿灯。第一批（provideUnitRegistry）与第二批
 * （providePlayerRuntimeService）均已实测。
 */
@DisplayName("阶段 A：L0 能力底座入图后的编译期零环守卫")
class BattleContextGraphAcyclicTest {

    private static final String MODULE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleContextModule.java";

    private static final String SESSION_MODULE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleSessionModule.java";

    private static final String UNIT_PROVIDER = "UnitRegistry provideUnitRegistry(";

    private static final String PLAYER_SERVICE_PROVIDER =
        "BattlePlayerRuntimeService providePlayerRuntimeService(";

    private static final String PLAYER_LOOKUP_PROVIDER = "BattlePlayerLookup providePlayerLookup(";

    private static final String CONFIG_PROVIDER = "BattleConfigLookup provideConfigLookup(";

    @Test
    @DisplayName("directMoveCreatesCycle：图可构建，且两批 L0 provider 均未反向依赖战斗根对象")
    void directMoveCreatesCycleIsBlockedByDagger() throws IOException {
        BattleSession session = BattleSessions.create(9201L, "Battle-9201");
        assertNotNull(session.getUnitRegistry(), "图构建成功即证明编译期 0 环");
        assertNotNull(session.getPlayerRuntimeService(), "第二批 service 由图提供");

        String source = readModule();
        assertInjectOnly(readSource("UnitRegistry"));
        assertInjectOnly(readSource("BattlePlayerRuntimeService"));
        assertInjectOnly(readSource("BattleConfigLookupImpl"));
        assertNoReverseDependency(providerSignature(source, "BattleRuntimeState provideRuntimeState("));
        assertInjectOnly(readSource("BattleRuntimeContext"));
        assertInjectOnly(readSource("BattleIdentityAccessImpl"));
        assertInjectOnly(readSource("RobotSkillMemory"));
        assertInjectOnly(readSource("BattleRobotSkillMemoryAccessImpl"));
        assertNotNull(session.getCapabilityBundle().getSkillConfig(), "根对象 SHALL 经 BattleConfigLookup 拿到进程级配置");
        assertNotNull(session.getCapabilityBundle().getUnitConfig(), "根对象 SHALL 经 BattleConfigLookup 拿到进程级配置");
    }

    @Test
    @DisplayName("aggregateContextNoCycle：L0 底座同场复用、跨场隔离")
    void aggregateContextNoCycleKeepsL0Isolated() {
        BattleSession first = BattleSessions.create(9202L, "Battle-9202");
        BattleSession second = BattleSessions.create(9203L, "Battle-9203");

        assertSame(first.getUnitRegistry(), first.getUnitRegistry(), "同一组件内 SHALL 复用同一 L0 实例");
        assertTrue(first.getUnitRegistry() != second.getUnitRegistry(), "跨战斗 SHALL NOT 共享 L0 实例");
        assertSame(first.getPlayerRuntimeService(), first.getPlayerRuntimeService(),
            "同一组件内 SHALL 复用同一 service 实例");
        assertTrue(first.getPlayerRuntimeService() != second.getPlayerRuntimeService(),
            "跨战斗 SHALL NOT 共享 service 实例");
        assertSame(first.getPlayerRuntimeService().getPlayerRegistry(), first.getPlayerRegistry(),
            "窄接口绑定与运行时装配 SHALL 指向同一 PlayerRegistry");
    }

    @Test
    @DisplayName("第一批：UnitRegistry provider 只依赖叶子对象")
    void l0UnitProviderDependsOnlyOnLeaves() throws IOException {
        String carrier = readSource("UnitRegistry");
        assertInjectOnly(carrier);
        assertTrue(carrier.contains("SkillConfigLookup"), "进程级配置窄接口应由图注入");
        assertFalse(carrier.contains("SkillConfigManager"),
            "SHALL NOT 直接持有跨族配置管理器实现类型（真红：回添具体类型 SHALL FAIL）");
        assertTrue(carrier.contains("LongSupplier"), "战斗内 ID 序列应由图注入");
        assertTrue(carrier.contains("BattleSkillFactory"), "技能工厂应为无状态叶子");
    }

    @Test
    @DisplayName("第二批：BattlePlayerLookup 绑定到 service 持有的权威实现且无反向依赖")
    void playerLookupBindsToServiceOwnedRegistry() throws IOException {
        String source = readModule();
        String lookup = providerSignature(source, PLAYER_LOOKUP_PROVIDER);
        assertTrue(lookup.contains("PlayerRegistry"),
            "窄接口 SHALL 绑定到编译期图构造的 PlayerRegistry，避免两份实例");
        assertNoReverseDependency(lookup);

        String service = readSource("BattlePlayerRuntimeService");
        assertTrue(service.contains("PlayerBindingTable"),
            "service SHALL 由 dao 层玩家绑定表注入，避免两份实例");
        assertTrue(service.contains("bindPlayerRegistry"),
            "service SHALL 经后置 bind 拿图内 PlayerRegistry，SHALL NOT 手写 new");
        assertInjectOnly(service);
    }

    @Test
    @DisplayName("第三批：BattleConfigLookup provider 只依赖进程级配置且无反向依赖")
    void configLookupDependsOnlyOnProcessSingletons() throws IOException {
        String carrier = readSource("BattleConfigLookupImpl");
        assertInjectOnly(carrier);
        assertTrue(carrier.contains("UnitConfigManager") && carrier.contains("SkillConfigManager")
            && carrier.contains("MapBaseConfigManager"), "配置窄接口 SHALL 只依赖进程级配置管理器");
        assertFalse(carrier.contains("BattleSeed"),
            "配置查询为进程级能力，SHALL NOT 依赖本场战斗入参");
    }

    @Test
    @DisplayName("单轨化批 0：窄接口 provider 只依赖能力发布承载者，不反向依赖根对象")
    void sessionModuleNarrowProvidersDependOnBundle() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_MODULE_REL), StandardCharsets.UTF_8);
        String[] providers = {"BattleCommandAccess provideCommandAccess(",
            "BattleNotifyGateway provideNotifyGateway(",
            "BattlePlayerIntentLookup providePlayerIntentLookup("};
        String[] carriers = {"BattleCommandAccessImpl", "BattleNotifyGatewayHandle",
            "BattlePlayerIntentLookupImpl"};
        for (int i = 0; i < providers.length; i++) {
            String signature = providerSignature(source, providers[i]);
            assertTrue(signature.contains(carriers[i]),
                providers[i] + " SHALL 由图构造的具名承载者绑定，不经过根对象转发");
            assertNoReverseDependency(signature);
        }
    }

    @Test
    @DisplayName("2.6：BattleSessionModule 的参数型 provider SHALL NOT 反向依赖根对象")
    void sessionModuleProvidersNeverDependOnRoot() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_MODULE_REL), StandardCharsets.UTF_8);
        for (String provider : new String[] {"BattleCommandAccess provideCommandAccess(",
            "BattleNotifyGateway provideNotifyGateway(",
            "BattlePlayerIntentLookup providePlayerIntentLookup("}) {
            String signature = providerSignature(source, provider);
            assertFalse(signature.contains("BattleSession"),
                provider + " SHALL NOT 以根对象为参数，2.6 终态 SHALL 由图内依赖构造");
        }
    }

    /** 断言承载者由 @Inject 构造器入图且不反向依赖根对象。 */
    private static void assertInjectOnly(String classSource) {
        int at = classSource.indexOf("@Inject");
        assertTrue(at >= 0, "承载者 SHALL 由 @Inject 构造器入图");
        int end = classSource.indexOf(") {", at);
        assertTrue(end > at, "构造器签名应可读");
        assertFalse(classSource.substring(at, end).contains("BattleSession"),
            "承载者构造器 SHALL NOT 反向依赖根对象");
    }

    /** 断言 provider 签名里没有战斗根对象或战斗级 service 的反向依赖。 */
    private static void assertNoReverseDependency(String signature) {
        assertFalse(signature.contains("BattleSession"),
            "L0 provider SHALL NOT 反向依赖 BattleSession；加回去会让 Dagger 报环（真红已实测）");
        assertFalse(signature.contains("CombatService") || signature.contains("MovementService")
            || signature.contains("TickSystem") || signature.contains("AppService"),
            "L0 provider SHALL NOT 依赖任何以窄接口为构造参数的战斗级 service");
    }

    /** 截取指定 provider 的签名，用于静态依赖边断言。 */
    private static String providerSignature(String source, String startMarker) {
        int start = source.indexOf(startMarker);
        assertTrue(start >= 0, startMarker + " 必须存在");
        int end = source.indexOf(") {", start);
        assertTrue(end > start, startMarker + " 签名必须可读");
        return source.substring(start, end + 1);
    }

    /** 读取指定战斗内类的源码，用于 @Inject 构造器形态断言。 */
    private static String readSource(String className) throws IOException {
        String rel = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";
        String[] dirs = {"ai/robot", "battle/world", "battle/model", "battle/manager"};
        for (String dir : dirs) {
            Path candidate = repoRoot().resolve(rel + dir + "/" + className + ".java");
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
        }
        throw new IllegalStateException("Cannot locate " + className);
    }

    /** 读取 L0 装配模块源码。 */
    private static String readModule() throws IOException {
        return Files.readString(repoRoot().resolve(MODULE_REL), StandardCharsets.UTF_8);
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
