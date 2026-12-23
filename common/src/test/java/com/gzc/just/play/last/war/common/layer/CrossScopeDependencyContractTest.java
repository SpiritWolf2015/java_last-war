package com.gzc.just.play.last.war.common.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 跨契约族 DI 依赖门禁的接入与判据验收。
 *
 * <p>静态部分锁定门禁已挂进 check_all.py 第 14 步、产物注入、评审维度、规则文档与判据形态；
 * 动态部分在真实仓库上全量执行一次门禁，确认零违规。
 */
@DisplayName("跨契约族 DI 依赖：门禁接入与判据")
class CrossScopeDependencyContractTest {

    private static final String GATE = "scripts/ci/check_cross_scope_dependency.py";

    private static final String ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String ENTRY = "scripts/ci/check_all.py";

    /** S1：跨族字段与构造参数两类引用 SHALL 都被计入，且方向统计齐全。 */
    @Test
    @DisplayName("S1 报告 SHALL 含字段与构造参数两类引用及方向统计")
    void scenarioS1_reportCoversFieldsAndCtorParams() {
        String gate = read(GATE);
        assertTrue(gate.contains("refs.append((\"field\", tn))"), "field refs must be collected");
        assertTrue(gate.contains("refs.append((\"ctor\", tn))"), "constructor refs must be collected");
        assertTrue(gate.contains("type_names"), "generic parameter inner types must be expanded");
        assertTrue(gate.contains("by_how"), "report must classify by ref form");
        assertTrue(gate.contains("by_dir"), "report must classify by contract family direction");
        assertTrue(gate.contains("unique_targets"), "report must count unique targets");
    }

    /** S2：报告口径与门禁口径 SHALL 一致，由同一 measure 结果驱动。 */
    @Test
    @DisplayName("S2 报告与门禁 SHALL 由同一实测集合驱动")
    void scenarioS2_reportAndGateShareMeasurement() {
        String gate = read(GATE);
        assertTrue(gate.contains("measured, refs = measure(root)"), "both modes share measure()");
        assertTrue(gate.contains("print_report(measured, refs)"), "report consumes measured and refs");
        assertTrue(gate.contains("evaluate(measured, entries, parse_errors)"), "gate consumes measured");
    }

    /** S3：裸数组字段 SHALL 被检出，SHALL NOT 因 final 修饰而放行。 */
    @Test
    @DisplayName("S3 裸数组字段 SHALL 被检出且给出字段名")
    void scenarioS3_bareArrayFieldsAreDetected() {
        String gate = read(GATE);
        assertTrue(gate.contains("BARE_ARRAY_RE"), "bare array matcher must exist");
        assertTrue(gate.contains("array_fields"), "array field collector must exist");
        assertTrue(gate.contains("CROSS_SCOPE_MUTABLE_TARGET"), "mutable target must be reported");
        assertTrue(gate.contains("PENDING_ARRAY_FIELDS"), "pending array fields must be listed");
        assertTrue(gate.contains("SCAN_ARRAY_FIELD_TRUE_RED"), "true-red case must lock array matcher");
    }

    /** S4：改为不可变集合后 SHALL 判定发布后只读并恢复绿灯。 */
    @Test
    @DisplayName("S4 不可变集合改造后 SHALL 判定发布后只读")
    void scenarioS4_immutableCollectionRestoresGreen() {
        String gate = read(GATE);
        assertTrue(gate.contains("IMMUTABLE_INIT_RE"), "immutable init matcher must exist");
        assertTrue(gate.contains("READONLY_AFTER_IMMUTABLE_GREEN"), "true-red case must lock readonly judgement");
        assertTrue(gate.contains("READONLY_TARGET_REGISTERED"), "readonly targets must be evicted");
        assertTrue(gate.contains("Immutable(?:List|Set|Map)"), "Guava immutable init matcher must exist");
        assertTrue(gate.contains("IMMUTABLE_LIST_RECOGNIZED_TRUE_RED"),
            "true-red case must lock Guava immutable collection recognition");
    }

    /** S11：Guava 不可变集合字段 SHALL 被判为发布后只读。 */
    @Test
    @DisplayName("S11 Guava 不可变集合字段 SHALL 被判为发布后只读")
    void scenarioS11_guavaImmutableCollectionIsReadonly() {
        String gate = read(GATE);
        assertTrue(gate.contains("COLLECTION_RE"), "collection matcher must exist");
        assertTrue(gate.contains("[A-Za-z_]"), "collection matcher SHALL accept type-name prefixes");
        assertTrue(gate.contains("IMMUTABLE_LIST_RECOGNIZED_TRUE_RED"),
            "true-red case must lock the Guava readonly judgement");
        String[] result = runGate("--self-test");
        assertEquals("0", result[0], "self-test output: " + result[1]);
        assertTrue(result[1].contains("failed=0"), "self-test output: " + result[1]);
    }

    /** S12：可变集合实现字段 SHALL 被拦截且真红锁定判据不退化。 */
    @Test
    @DisplayName("S12 可变集合实现字段 SHALL 被拦截且真红锁定")
    void scenarioS12_mutableCollectionIsBlockedAndLocked() {
        String gate = read(GATE);
        assertTrue(gate.contains("?(?:Map|List|Set|Collection|Deque|Queue)"),
            "collection regex SHALL keep the prefixed-collection form");
        assertTrue(gate.contains("MUTABLE_ARRAYLIST_TRUE_RED"),
            "true-red case must lock mutable collection detection");
        assertTrue(gate.contains("OLD_PREFIX_REGEX_TRUE_RED"),
            "true-red case must lock the collection regex against regression");
        assertTrue(gate.contains("mutable-collection-field"), "mutable collection reason must exist");
    }

    /** S5：owner 线程独占可写运行态 SHALL 在清单中显式分类。 */
    @Test
    @DisplayName("S5 owner 线程独占可写运行态 SHALL 显式分类")
    void scenarioS5_ownerThreadWritableIsClassified() {
        String gate = read(GATE);
        assertTrue(gate.contains("OWNER_WRITABLE_TARGETS"), "owner-writable classification must exist");
        assertTrue(gate.contains("owner-thread-writable"), "category must be present");
        assertTrue(gate.contains("不适用不可变化"), "legend must state not-applicable");
        String allowlist = read(ALLOWLIST);
        assertTrue(allowlist.contains("GameUnit|"),
            "GameUnit ring buffer must stay registered");
        assertTrue(allowlist.contains("|4|owner-thread-writable|"),
            "GameUnit ring buffer must be classified as owner-thread-writable");
    }

    /** S6：新增跨族引用与计数抬高 SHALL 被阻断。 */
    @Test
    @DisplayName("S6 未登记目标与计数抬高 SHALL 被阻断")
    void scenarioS6_newTargetAndRefsIncreaseAreBlocked() {
        String gate = read(GATE);
        assertTrue(gate.contains("UNDECLARED_CROSS_SCOPE_TARGET"), "undeclared target must be blocked");
        assertTrue(gate.contains("REFS_INCREASE"), "ref count increase must be blocked");
        assertTrue(gate.contains("ARRAY_FIELDS_INCREASE"), "array field increase must be blocked");
        assertTrue(gate.contains("UNDECLARED_TRUE_RED"), "true-red case must lock undeclared judgement");
        assertTrue(gate.contains("REFS_INCREASE_TRUE_RED"), "true-red case must lock refs judgement");
    }

    /** S7：STALE 与只读化销项 SHALL 被强制。 */
    @Test
    @DisplayName("S7 STALE 与只读化销项 SHALL 被强制")
    void scenarioS7_staleAndReadonlyEvictionAreEnforced() {
        String gate = read(GATE);
        assertTrue(gate.contains("STALE "), "stale eviction must exist");
        assertTrue(gate.contains("STALE_COUNTS"), "count shrink must be enforced");
        assertTrue(gate.contains("READONLY_TARGET_REGISTERED"), "readonly eviction must be enforced");
        assertTrue(gate.contains("STALE_TRUE_RED"), "true-red case must lock stale judgement");
        String allowlist = read(ALLOWLIST);
        assertTrue(allowlist.contains("只减不增"), "allowlist header must document shrink-only");
    }

    /** S8：真红自测 SHALL 锁定判据不被改空。 */
    @Test
    @DisplayName("S8 具名真红自测 SHALL 全绿")
    void scenarioS8_selfTestIsGreen() {
        String[] result = runGate("--self-test");
        assertEquals("0", result[0], "self-test output: " + result[1]);
        assertTrue(result[1].contains("failed=0"), "self-test output: " + result[1]);
    }

    /** S9：门禁 SHALL 有强制执行点而非只留在文档。 */
    @Test
    @DisplayName("S9 门禁 SHALL 挂到统一入口、产物注入与评审维度")
    void scenarioS9_gateIsWiredIntoEnforcementPoints() {
        String entry = read(ENTRY);
        assertTrue(entry.contains("check_cross_scope_dependency.py"), "gate script must be referenced");
        assertTrue(entry.contains("[14/14] cross-scope dependency"), "gate must be step 14 of 14");
        assertTrue(entry.contains("cross_scope_script"), "check_all SHALL 校验门禁脚本存在");
        String config = read("openspec/config.yaml");
        assertTrue(config.contains("check_cross_scope_dependency.py"),
            "openspec config SHALL inject the gate rule");
        String workflow = read(".codebuddy/workflows/change-review.js");
        assertTrue(workflow.contains("cross-scope-di"),
            "change-review SHALL carry the cross-scope review dimension");
        String rules = read(".codebuddy/rules/BattleSession拆分开发规则.md");
        assertTrue(rules.contains("check_cross_scope_dependency.py"),
            "layer rules SHALL cite the gate");
    }

    /** S10：真实仓库上全量执行门禁 SHALL 零违规。 */
    @Test
    @DisplayName("S10 当前仓库 SHALL 通过门禁")
    void scenarioS10_repositoryPassesTheGate() {
        String[] result = runGate("--root", repoRoot().toString());
        assertEquals("0", result[0], "gate output: " + result[1]);
        assertTrue(result[1].contains("violations=0"), "gate output: " + result[1]);
        assertFalse(result[1].contains("VIOLATION "), "gate output: " + result[1]);
    }

    /** 以指定参数真实执行门禁脚本，返回 {退出码, 合并输出}。 */
    private static String[] runGate(String... args) {
        List<String> command = new ArrayList<>();
        command.add(pythonExecutable());
        command.add(repoRoot().resolve(GATE).toString());
        for (String arg : args) {
            command.add(arg);
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(repoRoot().toFile());
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new String[]{Integer.toString(process.waitFor()), output};
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run cross-scope dependency gate", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running cross-scope dependency gate", e);
        }
    }

    /** 探测可用的 Python 3 解释器（Windows 常为 python，Linux 常为 python3）。 */
    private static String pythonExecutable() {
        String[] candidates = {"python", "python3"};
        for (String candidate : candidates) {
            try {
                Process probe = new ProcessBuilder(candidate, "--version")
                    .directory(repoRoot().toFile()).redirectErrorStream(true).start();
                probe.getInputStream().readAllBytes();
                if (probe.waitFor() == 0) {
                    return candidate;
                }
            } catch (IOException e) {
                // 该候选不存在，尝试下一个
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while probing Python", e);
            }
        }
        throw new IllegalStateException("Python 3 not found (tried python, python3)");
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        try {
            return Files.readString(repoRoot().resolve(rel), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + rel, e);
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
        throw new IllegalStateException("Repository root not found");
    }
}
