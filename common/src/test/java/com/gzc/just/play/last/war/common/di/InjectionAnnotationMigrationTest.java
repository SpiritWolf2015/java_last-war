package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 第 5 批注入注解切换的静态门禁（决策 14）。
 *
 * <p>扫描全库 src/main/java，锁定「Spring 专有注入注解已切换为 JSR-330」的成果：
 * 无裸 {@code @Autowired}、无 Spring {@code @Qualifier} import、
 * {@code @Inject} 注入点字段非 private（dagger-compiler 硬约束）、
 * 可选依赖 {@code @Autowired(required = false)} 数量恒为登记值。
 */
@DisplayName("第 5 批：注入注解从 Spring 切换到 JSR-330")
class InjectionAnnotationMigrationTest {

    private static final String[] MODULES = {
        "common", "scene-server", "gate-server", "login-server",
        "central-server", "balance-server", "robot-client", "all-in-one"
    };

    private static final String SPRING_AUTOWIRED_IMPORT =
        "import org.springframework.beans.factory.annotation.Autowired;";
    private static final String SPRING_QUALIFIER_IMPORT =
        "import org.springframework.beans.factory.annotation.Qualifier;";
    private static final String INJECT_IMPORT = "import javax.inject.Inject;";
    private static final String NAMED_IMPORT = "import javax.inject.Named;";
    private static final int LOCKED_OPTIONAL_AUTOWIRED = 29;
    private static final int MIN_INJECT_IMPORT_FILES = 100;
    private static final int MIN_NAMED_IMPORT_FILES = 14;

    /** 裸 @Autowired（字段注入）SHALL 全部切换为 @Inject。 */
    @Test
    void bareSpringAutowiredIsFullyMigrated() {
        List<String> offenders = new ArrayList<>();
        for (Path file : productionSources()) {
            for (String line : readLines(file)) {
                String trimmed = line.trim();
                if (isComment(trimmed)) {
                    continue;
                }
                if (trimmed.contains("@Autowired") && !trimmed.contains("@Autowired(")) {
                    offenders.add(file + " -> " + trimmed);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "bare @Autowired remains: " + offenders);
    }

    /** Spring @Qualifier import SHALL 全部切换为 javax.inject.Named。 */
    @Test
    void springQualifierImportIsRemoved() {
        List<String> offenders = new ArrayList<>();
        for (Path file : productionSources()) {
            if (readLines(file).contains(SPRING_QUALIFIER_IMPORT)) {
                offenders.add(file.toString());
            }
        }
        assertTrue(offenders.isEmpty(), "Spring @Qualifier import remains: " + offenders);
    }

    /** JSR-330 @Inject / @Named SHALL 覆盖本批切换规模。 */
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

    /** @Inject 注入点的字段 SHALL NOT 为 private（dagger-compiler 硬约束）。 */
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

    /** 可选依赖 @Autowired(required = false) 数量 SHALL 锁定，防止新增 Spring 专有注入。 */
    @Test
    void optionalAutowiredCountIsLocked() {
        int count = 0;
        for (Path file : productionSources()) {
            for (String line : readLines(file)) {
                String trimmed = line.trim();
                if (!isComment(trimmed) && trimmed.contains("@Autowired(required")) {
                    count++;
                }
            }
        }
        assertEquals(LOCKED_OPTIONAL_AUTOWIRED, count,
            "@Autowired(required = false) count changed; update decision 14 when intentionally changed");
    }

    /** Spring @Autowired import SHALL 只因可选依赖保留，数量与锁定值一致的文件集合一致。 */
    @Test
    void springAutowiredImportOnlyInOptionalFiles() {
        List<String> offenders = new ArrayList<>();
        for (Path file : productionSources()) {
            List<String> lines = readLines(file);
            if (!lines.contains(SPRING_AUTOWIRED_IMPORT)) {
                continue;
            }
            boolean hasOptional = false;
            for (String line : lines) {
                String trimmed = line.trim();
                if (!isComment(trimmed) && trimmed.contains("@Autowired(required")) {
                    hasOptional = true;
                    break;
                }
            }
            if (!hasOptional) {
                offenders.add(file.toString());
            }
        }
        assertTrue(offenders.isEmpty(),
            "Spring @Autowired import without optional dependency: " + offenders);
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
                walk.filter(p -> p.toString().endsWith(".java")).forEach(result::add);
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
