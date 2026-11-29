package com.gzc.just.play.last.war.common.hotswap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 禁止 switch 语法的源码语义锁（Scenario S1 / S2 / S3 / S4）。
 *
 * <p>锁定「H3 无条件禁所有 switch、不再做枚举类型推断」「临时基线只豁免 H3 且无 STALE」
 * 「所有含 switch 的生产文件都在基线内」「规则文档与四类强制注入点已同步」。</p>
 */
@DisplayName("禁止 switch 语法：门禁判据 / 基线 / 零残留 / 注入点（S1/S2/S3/S4）")
class HotswapShapeContractTest {

    private static final String[] MODULES = {"common", "scene-server", "gate-server", "login-server",
        "central-server", "balance-server", "robot-client", "all-in-one"};

    private static final Pattern SWITCH = Pattern.compile("\\bswitch\\s*\\(");

    private static final String GATE = "scripts/ci/check_hotswap_shape.py";

    private static final String ALLOWLIST = "scripts/ci/hotswap_shape_allowlist.txt";

    @Test
    @DisplayName("S1 H3 SHALL 无条件禁止所有 switch，SHALL NOT 回退到枚举常量集合推断")
    void s1_gateShallBanAllSwitchForms() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("for sw in SWITCH.finditer(cleaned):"),
            "S1 H3 SHALL 遍历每个 switch 命中");
        assertTrue(gate.contains("switch 语法 SHALL NOT 使用"),
            "S1 H3 SHALL 明确禁止 switch 语法");
        assertFalse(gate.contains("ENUM_CASE"),
            "S1 SHALL NOT 恢复 case 标签大小写/枚举集合推断（真红：改回旧判据 SHALL FAIL）");
        assertFalse(gate.contains("ENUM_CONSTANTS"), "S1 SHALL NOT 恢复枚举常量集合");
        assertFalse(gate.contains("collect_enum_constants"), "S1 SHALL NOT 恢复枚举收集器");
        assertTrue(gate.contains("def run_self_test()"), "S1 SHALL 有七类形态自测");
        assertTrue(gate.contains("if run_self_test() != 0:"),
            "S1 门禁 SHALL 先跑自测（真红：删接入 SHALL FAIL）");
    }

    @Test
    @DisplayName("S2 临时基线 SHALL 只豁免 H3、无重复、且不含已无 switch 的条目")
    void s2_allowlistShallOnlyExemptH3() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("h3_issues") && gate.contains("other_issues"),
            "S2 基线 SHALL 只过滤 H3，H1/H2 仍拦");
        assertTrue(gate.contains("STALE"), "S2 SHALL 有 STALE 销项判据");

        Path root = repoRoot();
        List<String> lines = Files.readAllLines(root.resolve(ALLOWLIST), StandardCharsets.UTF_8);
        Set<String> baseline = new HashSet<>();
        for (String line : lines) {
            String item = line.trim();
            if (item.isEmpty() || item.startsWith("#")) {
                continue;
            }
            assertTrue(item.endsWith(".java"), "基线条目 SHALL 是 .java 路径: " + item);
            baseline.add(item.replace('\\', '/'));
        }
        assertEquals(lines.size() - countComments(lines), baseline.size(), "基线 SHALL 无重复条目");
        assertTrue(baseline.size() <= 38, "基线 SHALL 只减不增（临时登记 38 个存量文件）");
        for (String rel : baseline) {
            Path file = root.resolve(rel);
            assertTrue(Files.isRegularFile(file), "基线文件 SHALL 存在: " + rel);
            String stripped = strip(Files.readString(file, StandardCharsets.UTF_8));
            assertTrue(SWITCH.matcher(stripped).find(),
                "基线文件 SHALL 仍含 switch，否则 SHALL 报 STALE 销项: " + rel);
        }
    }

    @Test
    @DisplayName("S3 所有含 switch 的生产文件 SHALL 都在基线内，零逃逸")
    void s3_noSwitchShallEscapeGate() throws IOException {
        Path root = repoRoot();
        Set<String> switchFiles = new HashSet<>();
        for (String module : MODULES) {
            Path src = root.resolve(module + "/src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            List<Path> files = Files.walk(src).toList();
            for (Path file : files) {
                if (!file.toString().endsWith(".java")) {
                    continue;
                }
                String stripped = strip(Files.readString(file, StandardCharsets.UTF_8));
                if (SWITCH.matcher(stripped).find()) {
                    switchFiles.add(root.relativize(file).toString().replace('\\', '/'));
                }
            }
        }
        Set<String> baseline = new HashSet<>();
        List<String> lines = Files.readAllLines(root.resolve(ALLOWLIST), StandardCharsets.UTF_8);
        for (String line : lines) {
            String item = line.trim();
            if (item.isEmpty() || item.startsWith("#")) {
                continue;
            }
            baseline.add(item.replace('\\', '/'));
        }
        assertTrue(baseline.containsAll(switchFiles),
            "S3 每个含 switch 的生产文件 SHALL 在临时基线内（真红：插一个 switch 到已销项文件 SHALL FAIL）");
    }

    @Test
    @DisplayName("S4 规则文档与四类强制执行点 SHALL 同步为禁止 switch 语法")
    void s4_injectionPointsShallExist() throws IOException {
        String checkAll = readRepo("scripts/ci/check_all.py");
        assertTrue(checkAll.contains("[5/12] hotswap shape"),
            "S4 check_all 第 5 步 SHALL 存在（真红：删掉 SHALL FAIL）");
        assertTrue(checkAll.contains("no lambda/anon/switch"), "S4 第 5 步标题 SHALL 同步");

        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("any switch syntax"),
            "S4 config.yaml 规则注入 SHALL 存在（真红：删掉 SHALL FAIL）");

        String review = readRepo(".codebuddy/workflows/change-review.js");
        assertTrue(review.contains("H3 无 switch 语法"), "S4 change-review 维度 SHALL 同步");

        String rule = readRepo(".codebuddy/rules/JVM热更友好编码规范.md");
        assertTrue(rule.contains("禁止任何"), "S4 规则文档 SHALL 禁止所有 switch");
        assertTrue(rule.contains("不再做枚举类型推断"), "S4 规则文档 SHALL 删除旧精确化例外");
        assertFalse(rule.contains("真 enum-switch 不会漏报"), "S4 SHALL NOT 保留错误假设");

        String principles = readRepo("openspec/architecture-principles.md");
        assertTrue(principles.contains("任何 `switch` 语法"), "S4 A10 检查项 17/18 SHALL 同步");
    }

    private static int countComments(List<String> lines) {
        int count = 0;
        for (String line : lines) {
            if (line.trim().isEmpty() || line.trim().startsWith("#")) {
                count++;
            }
        }
        return count;
    }

    /** 剔除注释与字符串字面量，避免把说明性文字里的 switch 误判为代码。 */
    private static String strip(String text) {
        StringBuilder out = new StringBuilder();
        int state = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
            if (state == 0) {
                if (c == '/' && next == '/') {
                    state = 1;
                    i++;
                } else if (c == '/' && next == '*') {
                    state = 2;
                    i++;
                } else if (c == '"') {
                    state = 3;
                } else if (c == '\'') {
                    state = 4;
                } else {
                    out.append(c);
                }
            } else if (state == 1) {
                if (c == '\n') {
                    state = 0;
                    out.append('\n');
                }
            } else if (state == 2) {
                if (c == '*' && next == '/') {
                    state = 0;
                    i++;
                } else if (c == '\n') {
                    out.append('\n');
                }
            } else {
                char quote = state == 3 ? '"' : '\'';
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    state = 0;
                } else if (c == '\n') {
                    out.append('\n');
                }
            }
        }
        return out.toString();
    }

    /** 读仓库内任意文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String readRepo(String pathFromRepoRoot) throws IOException {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.exists(fromModule)) {
            return Files.readString(fromModule, StandardCharsets.UTF_8);
        }
        throw new IOException("Source not found: " + pathFromRepoRoot);
    }

    private static Path repoRoot() {
        Path direct = Path.of("openspec");
        if (Files.isDirectory(direct)) {
            return Path.of(".");
        }
        Path fromModule = Path.of("../openspec");
        if (Files.isDirectory(fromModule)) {
            return Path.of("..");
        }
        throw new IllegalStateException("Repo root not found (openspec dir missing)");
    }
}
