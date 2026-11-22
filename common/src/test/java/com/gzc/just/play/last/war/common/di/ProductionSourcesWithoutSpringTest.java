package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 去 Spring Boot 第 6 批终态门禁：全库生产源码与测试源码 SHALL 零 {@code org.springframework} 引用。
 *
 * <p>覆盖 import、全限定名、Javadoc 与字符串字面量，防止 Spring 类型以任何形式回流；
 * classpath 级断言由 all-in-one 的 {@code StartupWithoutSpringTest} 承担。
 */
@DisplayName("第 6 批：全库源码零 Spring 引用门禁")
class ProductionSourcesWithoutSpringTest {

    private static final String[] MODULES = {
        "common", "scene-server", "gate-server", "login-server",
        "central-server", "balance-server", "robot-client", "all-in-one", "integration-test"
    };

    /** 生产源码 SHALL 不含任何 {@code org.springframework} 字样。 */
    @Test
    void productionSourcesHaveNoSpringReferences() {
        List<String> offenders = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repoRoot().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(src)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        if (line.contains("org.springframework")) {
                            offenders.add(file + " -> " + line.trim());
                        }
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to scan " + src, e);
            }
        }
        assertTrue(offenders.isEmpty(), "org.springframework references remain: " + offenders);
    }

    /** 测试源码 SHALL 不含任何 Spring import。 */
    @Test
    void testSourcesHaveNoSpringImports() {
        List<String> offenders = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repoRoot().resolve(module).resolve("src/test/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(src)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        if (line.trim().startsWith("import org.springframework")) {
                            offenders.add(file + " -> " + line.trim());
                        }
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to scan " + src, e);
            }
        }
        assertTrue(offenders.isEmpty(), "Spring imports remain in tests: " + offenders);
    }

    /** classpath SHALL 不含任何 Spring 类型（彻底零 springframework）。 */
    @Test
    void springIsAbsentFromClasspath() {
        assertThrows(ClassNotFoundException.class,
            () -> Class.forName("org.springframework.context.ApplicationContext"));
    }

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
