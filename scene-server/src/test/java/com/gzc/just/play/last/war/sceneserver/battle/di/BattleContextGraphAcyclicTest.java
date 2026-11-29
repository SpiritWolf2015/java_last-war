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
 * 运行时断言图能构建且 L0 底座跨场隔离；静态源码锁断言 L0 provider
 * SHALL NOT 反向依赖战斗根对象或任何战斗级 service。
 *
 * <p>真红验证：把 {@code BattleContextModule.provideUnitRegistry} 的参数加上
 * {@code BattleSession}，编译期即报
 * {@code [Dagger/DependencyCycle] Found a dependency cycle: BattleSession →
 * provideUnitRegistry → UnitRegistry → provideBattleSession → BattleSession}；
 * 同时本类的静态源码锁也会 FAIL。恢复参数后编译与测试均恢复绿灯。
 */
@DisplayName("阶段 A：L0 能力底座入图后的编译期零环守卫")
class BattleContextGraphAcyclicTest {

    private static final String MODULE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleContextModule.java";

    @Test
    @DisplayName("directMoveCreatesCycle：图可构建，且 L0 provider 未反向依赖战斗根对象")
    void directMoveCreatesCycleIsBlockedByDagger() throws IOException {
        BattleSession session = BattleSessions.create(9201L, "Battle-9201");
        assertNotNull(session.getUnitRegistry(), "图构建成功即证明编译期 0 环");

        String provider = providerSignature(readModule());
        assertFalse(provider.contains("BattleSession"),
            "L0 provider SHALL NOT 反向依赖 BattleSession；加回去会让 Dagger 报环（真红已实测）");
        assertFalse(provider.contains("CombatService") || provider.contains("MovementService")
            || provider.contains("TickSystem") || provider.contains("AppService"),
            "L0 provider SHALL NOT 依赖任何以窄接口为构造参数的战斗级 service");
    }

    @Test
    @DisplayName("aggregateContextNoCycle：L0 底座同场复用、跨场隔离")
    void aggregateContextNoCycleKeepsL0Isolated() {
        BattleSession first = BattleSessions.create(9202L, "Battle-9202");
        BattleSession second = BattleSessions.create(9203L, "Battle-9203");

        assertSame(first.getUnitRegistry(), first.getUnitRegistry(), "同一组件内 SHALL 复用同一 L0 实例");
        assertTrue(first.getUnitRegistry() != second.getUnitRegistry(), "跨战斗 SHALL NOT 共享 L0 实例");
    }

    @Test
    @DisplayName("L0 provider 只依赖叶子对象（进程级配置 / 本场入参 / 无状态工厂）")
    void l0ProviderDependsOnlyOnLeaves() throws IOException {
        String provider = providerSignature(readModule());
        assertTrue(provider.contains("SkillConfigManager"), "进程级配置应由图注入");
        assertTrue(provider.contains("BattleSeed"), "battleId 应取自本场入参而非战斗根对象");
        assertTrue(provider.contains("BattleSkillFactory"), "技能工厂应为无状态叶子");
    }

    /** 截取 provideUnitRegistry 的签名，用于静态依赖边断言。 */
    private static String providerSignature(String source) {
        int start = source.indexOf("UnitRegistry provideUnitRegistry(");
        assertTrue(start >= 0, "L0 provider 必须存在");
        int end = source.indexOf(") {", start);
        assertTrue(end > start, "L0 provider 签名必须可读");
        return source.substring(start, end + 1);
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
