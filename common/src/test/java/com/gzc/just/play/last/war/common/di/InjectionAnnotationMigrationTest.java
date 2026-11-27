package com.gzc.just.play.last.war.common.di;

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
 * JSR-330 注入形态门禁（去 Spring Boot 第 6 批）。
 *
 * <p>锁定「Spring 专有注入注解已清零」与「dagger-compiler 硬约束：{@code @Inject} 字段非 private」；
 * 全库零 Spring 引用由 {@code ProductionSourcesWithoutSpringTest} 统一承担。
 */
@DisplayName("第 6 批：JSR-330 注入形态门禁")
class InjectionAnnotationMigrationTest {

    private static final String[] MODULES = {
        "common", "scene-server", "gate-server", "login-server",
        "central-server", "balance-server", "robot-client", "all-in-one"
    };

    private static final String INJECT_IMPORT = "import javax.inject.Inject;";
    private static final String NAMED_IMPORT = "import javax.inject.Named;";
    /** change scene-constructor-injection 删除 45 处字段 @Inject 后规模下降，实测 57 个文件；下限 50 保留余量。 */
    private static final int MIN_INJECT_IMPORT_FILES = 50;
    /** change activate-battle-full-chain 删除零调用死工厂 CentralMiscConfiguration 后，@Named import 文件由 14 降为 13；
     * 下限同步为 13，语义仍为「JSR-330 覆盖规模未倒退」。 */
    private static final int MIN_NAMED_IMPORT_FILES = 13;

    /** Spring 专有 {@code @Autowired} SHALL 全部清零。 */
    @Test
    void noSpringAutowiredAnnotationRemains() {
        List<String> offenders = new ArrayList<>();
        for (Path file : productionSources()) {
            for (String line : readLines(file)) {
                String trimmed = line.trim();
                if (!isComment(trimmed) && trimmed.contains("@Autowired")) {
                    offenders.add(file + " -> " + trimmed);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "@Autowired remains: " + offenders);
    }

    /** JSR-330 {@code @Inject} / {@code @Named} SHALL 覆盖切换规模。 */
    @Test
    void jsr330AnnotationsArePresent() {
        int injectFiles = 0;
        int namedFiles = 0;
        for (Path file : productionSources()) {
            List<String> lines = readLines(file);
            if (lines.contains(INJECT_IMPORT)) {
                injectFiles++;
            }
            if (lines.contains(NAMED_IMPORT)) {
                namedFiles++;
            }
        }
        assertTrue(injectFiles >= MIN_INJECT_IMPORT_FILES,
            "javax.inject.Inject import files too few: " + injectFiles);
        assertTrue(namedFiles >= MIN_NAMED_IMPORT_FILES,
            "javax.inject.Named import files too few: " + namedFiles);
    }

    /** {@code @Inject} 注入点的字段 SHALL NOT 为 private（dagger-compiler 硬约束）。 */
    @Test
    void injectFieldsAreNotPrivate() {
        List<String> offenders = new ArrayList<>();
        for (Path file : productionSources()) {
            List<String> lines = readLines(file);
            for (int i = 0; i < lines.size() - 1; i++) {
                if (!lines.get(i).trim().equals("@Inject")) {
                    continue;
                }
                int j = i + 1;
                while (j < lines.size()
                    && (lines.get(j).trim().isEmpty() || lines.get(j).trim().startsWith("@"))) {
                    j++;
                }
                if (j >= lines.size()) {
                    continue;
                }
                String target = lines.get(j).trim();
                boolean fieldDeclaration = target.contains(";") && !target.contains("(");
                if (fieldDeclaration && target.startsWith("private ")) {
                    offenders.add(file + " -> " + target);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "@Inject private fields remain: " + offenders);
    }

    private static boolean isComment(String trimmed) {
        return trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*");
    }

    private static List<Path> productionSources() {
        Path repo = repoRoot();
        List<Path> result = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repo.resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(src)) {
                walk.filter(path -> path.toString().endsWith(".java")).forEach(result::add);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to scan " + src, e);
            }
        }
        return result;
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + file, e);
        }
    }
}
