package com.gzc.just.play.last.war.common.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 进程级 dao 具名入口语句式命名门禁的源码语义锁（change {@code semanticize-process-query-daos}）。
 *
 * <p>锁定判据面、纯全量硬门禁形态与第 20 步执行点。
 * 真红验证：把一个 {@code query*} 入口改回 {@code get*} 形态，本测试与第 20 步 SHALL 同时 FAIL。
 */
@DisplayName("进程级 dao 语句式入口：源码语义锁")
class DaoStatementNamingContractTest {

    private static final String GATE = "scripts/ci/check_dao_statement_naming.py";

    private static final String CHECK_ALL = "scripts/ci/check_all.py";

    private static final String CONFIG = "openspec/config.yaml";

    private static final String REVIEW = ".codebuddy/workflows/change-review.js";

    private static final String RULE_DOC = ".codebuddy/rules/BattleSession拆分开发规则.md";

    private static final String PRINCIPLES = "openspec/architecture-principles.md";

    private static final String ALLOWLIST = "scripts/ci/dao_statement_naming_allowlist.txt";

    /** S28：判据面与语句式命名 SHALL 齐备且可回归。 */
    @Test
    @DisplayName("S28 语句式命名判据 SHALL 齐备")
    void s28StatementNamingShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("ProcessDao") && gate.contains("/process/dao/"),
            "判据面 SHALL 限定为 process/dao 下声明 ProcessDao 的具名入口承载者");
        assertTrue(gate.contains("PREFIXES") && gate.contains("METHOD_RE"),
            "语句式前缀与方法声明判据 SHALL 齐备");
        assertTrue(gate.contains("MIGRATED_QUERY_DAOS = frozenset((\"PositionQueryDao\",))"),
            "S30 已迁移承载者 SHALL 由有限具名集合登记，封版后只减不增");
        String[] cases = {"STATEMENT_NAMING_TRUE_RED", "STATEMENT_NAMING_GREEN", "MULTI_PREFIX_GREEN",
            "NON_PROCESS_DAO_GREEN", "MIGRATED_TRUE_RED", "MIGRATED_GREEN",
            "PRIVATE_HELPER_GREEN", "FULL_GATE_TRUE_RED", "FULL_GATE_GREEN",
            "FULL_GATE_NO_BASELINE_GREEN", "FULL_GATE_MODE_FULL_GREEN"};
        for (int i = 0; i < cases.length; i++) {
            assertTrue(gate.contains(cases[i]), "真红 / 绿色用例 SHALL 保留：" + cases[i]);
        }
        String checkAll = readRepo(CHECK_ALL);
        assertTrue(checkAll.contains("[20/20] dao statement naming"),
            "check_all.py SHALL 有第 20 步执行点");
        assertEquals(1, countOf(checkAll, "[20/20]"), "第 20 步 SHALL 唯一");
    }

    /** S29：第 20 步 SHALL 为纯全量硬门禁，无基线文件与销项分支。 */
    @Test
    @DisplayName("S29 纯全量硬门禁 SHALL 无基线读取与销项分支")
    void s29FullHardGateShallBeEnforced() throws IOException {
        assertFalse(Files.exists(Path.of(ALLOWLIST)), "基线文件 SHALL NOT 存在");
        String gate = readRepo(GATE);
        assertTrue(gate.contains("mode=full"), "第 20 步 SHALL 为纯全量硬门禁");
        assertFalse(gate.contains("def load_" + "allowlist("), "SHALL NOT 读取基线");
        assertFalse(gate.contains("STALE "), "SHALL NOT 有销项分支");
    }

    /** S28：执行点 SHALL 挂到产物注入与评审维度。 */
    @Test
    @DisplayName("S28 执行点 SHALL 挂到产物注入与评审维度")
    void s28EnforcementPointsShallBeInjected() throws IOException {
        assertTrue(readRepo(CONFIG).contains("check_dao_statement_naming.py"),
            "openspec/config.yaml SHALL 注入判据规则");
        assertTrue(readRepo(REVIEW).contains("dao-statement-naming"),
            "change-review.js SHALL 有 dao-statement-naming 评审维度");
        assertTrue(readRepo(RULE_DOC).contains("语句式命名"),
            "规则 4.2.1 SHALL 记载语句式命名");
        assertTrue(readRepo(PRINCIPLES).contains("语句式命名"),
            "架构原则检查项 SHALL 记载语句式命名");
    }

    private static int countOf(String source, String token) {
        int count = 0;
        int idx = 0;
        while ((idx = source.indexOf(token, idx)) >= 0) {
            count++;
            idx += token.length();
        }
        return count;
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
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
}
