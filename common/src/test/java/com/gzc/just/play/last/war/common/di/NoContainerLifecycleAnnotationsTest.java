package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 运行时装配终态门禁：生产源码 SHALL 零容器生命周期注解，连接管理器 SHALL 由装配入口显式关闭。
 *
 * <p>scenarioS5：所有初始化与销毁由启动壳按确定顺序显式调用，SHALL NOT 依赖
 * {@code @PostConstruct} / {@code @PreDestroy} 容器回调。各服 {@code RuntimeWiringTest} 只覆盖
 * 本模块的类清单，本门禁按全库源码兜底，防止注解在 common 或未触及模块回流。
 */
@DisplayName("运行时装配：全库容器生命周期注解清零门禁")
class NoContainerLifecycleAnnotationsTest {

    private static final String[] MODULES = {
        "common", "scene-server", "gate-server", "login-server",
        "central-server", "balance-server", "robot-client", "all-in-one", "integration-test"
    };

    /** 生产源码 SHALL 不声明生命周期注解（含全限定名与 import），声明即失败。 */
    @Test
    void scenarioS5_productionSourcesDeclareNoLifecycleAnnotations() {
        List<String> offenders = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repoRoot().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            collectDeclarations(src, offenders);
        }
        assertTrue(offenders.isEmpty(), "container lifecycle annotations remain: " + offenders);
    }

    /** 引用连接管理器的装配入口 SHALL 在 {@code close()} 显式调用 {@code destroy()}。 */
    @Test
    void scenarioS5_connectionManagersAreClosedExplicitly() {
        List<String> offenders = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repoRoot().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            collectMissingCloses(src, offenders);
        }
        assertTrue(offenders.isEmpty(), "connection managers are not closed explicitly: " + offenders);
    }

    /** 逐行收集注解声明与生命周期注解 import。 */
    private static void collectDeclarations(Path src, List<String> offenders) {
        try (Stream<Path> walk = Files.walk(src)) {
            Iterator<Path> iterator = walk.iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                if (!file.toString().endsWith(".java")) {
                    continue;
                }
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String trimmed = line.trim();
                    boolean annotation = trimmed.startsWith("@")
                        && (trimmed.contains("PostConstruct") || trimmed.contains("PreDestroy"));
                    boolean imported = trimmed.startsWith("import jakarta.annotation.PostConstruct")
                        || trimmed.startsWith("import jakarta.annotation.PreDestroy");
                    if (annotation || imported) {
                        offenders.add(file + " -> " + trimmed);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to scan " + src, e);
        }
    }

    /** 收集引用了连接管理器却未显式关闭的装配入口。 */
    private static void collectMissingCloses(Path src, List<String> offenders) {
        try (Stream<Path> walk = Files.walk(src)) {
            Iterator<Path> iterator = walk.iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                if (!file.toString().endsWith("RuntimeBootstrap.java")) {
                    continue;
                }
                String content = Files.readString(file, StandardCharsets.UTF_8);
                if (content.contains("ServerConnectionManager")
                    && !content.contains("connectionManager.destroy()")) {
                    offenders.add(file.toString());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to scan " + src, e);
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
