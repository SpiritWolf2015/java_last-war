package com.gzc.just.play.last.war.sceneserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssignAccess;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.config.HeroBirthConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneServiceConfiguration;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * Requirement：AI 英雄类型 SHALL 差异化（spec A1）。
 *
 * <p>背景：BattleHeroTypeAssigner 与 BattleServiceHeroVarietyBootstrapTest 都已存在，
 * 但后者用反射手动注入 assigner，生产启动壳从未调用
 * SceneRuntimeConfiguration.battleHeroTypeAssigner(...)，导致 5 个 AI 恒为 10001。
 * 本类锁定「工厂方法参数 + 启动壳调用 + 构造后字段非 null」三段接线，移除任一即真红。
 */
@DisplayName("BattleHeroTypeAssigner 生产装配接线门禁")
class BattleHeroTypeAssignerWiringTest {

    private static final String BOOTSTRAP_SOURCE =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/bootstrap/"
            + "SceneRuntimeBootstrap.java";

    /** A1 工厂方法与构造器 SHALL 都带分配器参数。 */
    @Test
    @DisplayName("A1 工厂方法与 BattleService 构造器 SHALL 声明分配器参数")
    void scenarioA1_factoryAndConstructorDeclareAssigner() throws Exception {
        Method factory = SceneServiceConfiguration.class.getMethod("battleService",
            BattlePhaseDurationConfig.class, HeroBirthConfigManager.class,
            EnhancedBattleSessionManager.class, GateServerManager.class, BattleHeroTypeAssigner.class,
            com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager.class);
        assertNotNull(factory, "serviceFactory.battleService SHALL 接收 BattleHeroTypeAssigner");

        Constructor<BattleService> constructor = BattleService.class.getConstructor(
            BattlePhaseDurationConfig.class, HeroBirthConfigManager.class,
            EnhancedBattleSessionManager.class, GateServerManager.class, BattleHeroTypeAssignAccess.class,
            com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager.class,
            com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao.class,
            com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao.class,
            com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao.class,
            com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao.class,
            com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService.class,
            com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService.class,
            com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess.class,
            com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess.class,
            com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess.class,
            com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess.class);
        assertNotNull(constructor, "BattleService SHALL 由构造注入分配器窄接口");
    }

    /** A1 工厂构造出的 BattleService SHALL 真的持有分配器实例。 */
    @Test
    @DisplayName("A1 工厂构造的 BattleService 持有非 null 分配器")
    void scenarioA1_factoryProducesServiceWithAssigner() throws Exception {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager(),
            new com.gzc.just.play.last.war.sceneserver.config.UserHeroConfigManager(), BattleUserInfoServices.SERVICE);
        BattleService service = new SceneServiceConfiguration().battleService(
            new BattlePhaseDurationConfig(), new HeroBirthConfigManager(),
            mock(EnhancedBattleSessionManager.class), mock(GateServerManager.class), assigner,
            new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager());

        Field field = BattleService.class.getDeclaredField("heroTypeAssigner");
        field.setAccessible(true);
        assertSame(assigner, field.get(service), "生产装配 SHALL 把分配器注入 BattleService");
    }

    /** A1 启动壳 SHALL 构造分配器并把同一个实例交给 battleService 工厂。 */
    @Test
    @DisplayName("A1 启动壳构造分配器并传给 battleService")
    void scenarioA1_bootstrapWiresAssigner() throws Exception {
        String source = read(BOOTSTRAP_SOURCE);
        assertTrue(source.contains("runtimeConfig.battleHeroTypeAssigner("),
            "启动壳 SHALL 调用 runtimeConfig.battleHeroTypeAssigner");
        int factoryCall = source.indexOf("serviceFactory.battleService(");
        assertTrue(factoryCall >= 0, "启动壳 SHALL 调用 serviceFactory.battleService");
        int close = source.indexOf(')', factoryCall);
        assertTrue(source.substring(factoryCall, close).contains("battleHeroTypeAssigner"),
            "battleService 工厂调用 SHALL 传入 battleHeroTypeAssigner");
    }

    /** 读取仓库内 UTF-8 文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read " + path, e);
        }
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
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }
}
