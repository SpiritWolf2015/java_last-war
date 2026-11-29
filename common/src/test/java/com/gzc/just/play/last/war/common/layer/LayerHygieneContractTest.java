package com.gzc.just.play.last.war.common.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 四层架构卫生的源码语义锁（Scenario S1~S5）。
 *
 * <p>锁定「J1~J4 四项判据与自测接入」「基线子集格式与只减不增」「Hero 试点落点」
 * 「规则文档与五类强制注入点已同步」「批 3 游离类契约与 pojo 窄接口解耦」。
 * CI 全量扫描由 check_layer_hygiene.py 承担，本测试只锁源码形态，
 * 防止门禁被改空或试点被回退。
 */
@DisplayName("四层架构卫生：判据 / 基线 / Hero 试点 / 注入点 / 批 3 落点（S1~S5）")
class LayerHygieneContractTest {

    private static final String GATE = "scripts/ci/check_layer_hygiene.py";

    private static final String ALLOWLIST = "scripts/ci/layer_hygiene_allowlist.txt";

    private static final String AI_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/";

    private static final String UNIT_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/";

    private static final String BUFF_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/buff/";

    private static final String WORLD_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/";

    private static final Pattern HANDWRITTEN_METHOD = Pattern.compile(
        "(?m)^\\s*public\\s+(?!class\\b)(?!HeroAiState\\b)(?!HeroRobotAiState\\b)"
            + "[\\w<>,.?\\[\\] ]+\\s+\\w+\\s*\\(");

    @Test
    @DisplayName("S1 门禁 SHALL 含 J1~J4 四项判据、自测接入与 STALE 子集校验")
    void s1_gateShallCarryAllFourRules() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("if info.constants and contracts and not exempt_j1:"),
            "S1 J1 SHALL 检出契约类里的 static final 常量（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("if suffix and not contracts and not is_j2_exempt(name):"),
            "S1 J2 SHALL 检出带四层后缀却未声明契约的类");
        assertTrue(gate.contains("if contracts and suffix in SUFFIX_LAYER and suffix not in contracts:"),
            "S1 J3 SHALL 检出类名后缀与契约层次不一致");
        assertTrue(gate.contains("if info.transients and not resolve_serializable(name, infos):"),
            "S1 J4 SHALL 检出无 Serializable 语义的 transient");
        assertTrue(gate.contains("def resolve_contracts("),
            "S1 SHALL 沿 extends 链解析契约（真红：删继承解析 SHALL FAIL）");
        assertTrue(gate.contains("def resolve_serializable("),
            "S1 SHALL 沿 extends 链解析序列化语义");
        assertTrue(gate.contains("def run_self_test()"), "S1 SHALL 有七组自测");
        assertTrue(gate.contains("if run_self_test() != 0:"),
            "S1 门禁 SHALL 先跑自测（真红：删接入 SHALL FAIL）");
        assertTrue(gate.contains("def evaluate("), "S1 SHALL 有基线子集校验");
        assertTrue(gate.contains("STALE"), "S1 SHALL 有 STALE 销项判据");
    }

    @Test
    @DisplayName("S2 基线 SHALL 按「文件 + 判据子集」登记、无重复、只减不增")
    void s2_allowlistShallBePreciseAndShrinking() throws IOException {
        Path root = repoRoot();
        List<String> lines = Files.readAllLines(root.resolve(ALLOWLIST), StandardCharsets.UTF_8);
        List<String> entries = new ArrayList<>();
        for (String line : lines) {
            String item = line.trim();
            if (item.isEmpty() || item.startsWith("#")) {
                continue;
            }
            String[] parts = item.split("\\|", -1);
            assertTrue(parts.length >= 2, "S2 基线条目 SHALL 含 | 判据子集: " + item);
            assertTrue(parts[0].endsWith(".java"), "S2 条目 SHALL 是 .java 路径: " + item);
            for (String rule : parts[1].split(",")) {
                assertTrue(rule.equals("J1") || rule.equals("J2")
                        || rule.equals("J3") || rule.equals("J4"),
                    "S2 判据 SHALL 在 J1~J4 内: " + rule);
            }
            assertTrue(Files.isRegularFile(root.resolve(parts[0])),
                "S2 基线文件 SHALL 存在: " + parts[0]);
            entries.add(parts[0]);
        }
        assertEquals(entries.size(), new HashSet<>(entries).size(),
            "S2 基线 SHALL 无重复条目");
        assertTrue(entries.size() <= 86,
            "S2 基线 SHALL 只减不增（批 1 初始登记 86 条，后续逐批销项）");
        assertTrue(entries.size() >= 1, "S2 批 1 之后仍有存量待销项");
    }

    @Test
    @DisplayName("S3 Hero 试点 SHALL 常量归位、状态类贫血、旧游离类删除")
    void s3_heroPilotShallBeLanded() throws IOException {
        Path root = repoRoot();
        String consts = readRepo(UNIT_PKG + "HeroConsts.java");
        assertEquals(14, countOccurrences(consts, "public static final"),
            "S3 HeroConsts SHALL 承载 14 个常量（真红：删一个 SHALL FAIL）");
        assertTrue(consts.contains("BASE_REBORN_TIMES"), "S3 复活常量 SHALL 迁入");
        assertTrue(consts.contains("FURY_RUN_DURATION_MS"), "S3 Fury 常量 SHALL 迁入");
        assertTrue(consts.contains("GOODS_SPECIFICA_FLAG_PENDING"), "S3 物品常量 SHALL 迁入");

        String hero = readRepo(UNIT_PKG + "Hero.java");
        assertFalse(hero.contains("public static final int"),
            "S3 Hero SHALL NOT 再声明静态常量（真红：加回一个 SHALL FAIL）");
        assertFalse(hero.contains("transient HeroAiState"),
            "S3 Hero#heroAi SHALL NOT 标 transient（真红：加回 transient SHALL FAIL）");
        assertTrue(hero.contains("private HeroAiState heroAi = new HeroAiState(this);"),
            "S3 Hero#heroAi SHALL 指向运行态 POJO");
        assertTrue(hero.contains("HeroConsts.BASE_REBORN_TIMES"),
            "S3 Hero 构造器 SHALL 引用 HeroConsts");
        assertFalse(hero.contains("HeroAiController"), "S3 旧类名 SHALL NOT 残留");

        String state = readRepo(AI_PKG + "HeroAiState.java");
        assertTrue(state.contains("implements InBattlePojo"),
            "S3 HeroAiState SHALL 声明 InBattlePojo（真红：去掉 SHALL FAIL）");
        assertTrue(state.contains("@Getter") && state.contains("@Setter"),
            "S3 HeroAiState SHALL 由 Lombok 生成访问器");
        assertFalse(HANDWRITTEN_METHOD.matcher(state).find(),
            "S3 HeroAiState SHALL 零手写方法（真红：加回 startAutoAttack SHALL FAIL）");

        String robot = readRepo(AI_PKG + "HeroRobotAiState.java");
        assertTrue(robot.contains("extends HeroAiState"),
            "S3 HeroRobotAiState SHALL 继承基类契约");
        assertFalse(robot.contains("implements InBattleService"),
            "S3 子类 SHALL NOT 重复声明契约");
        assertFalse(HANDWRITTEN_METHOD.matcher(robot).find(),
            "S3 HeroRobotAiState SHALL 零手写方法");

        String utils = readRepo(AI_PKG + "HeroAiStateUtils.java");
        assertEquals(15, countOccurrences(utils, "public static void "),
            "S3 HeroAiStateUtils SHALL 承载 15 个迁出方法");
        assertTrue(utils.contains("AI_TICK_INTERVAL_MS"),
            "S3 AI_TICK_INTERVAL_MS SHALL 迁出契约类");

        assertFalse(Files.isRegularFile(root.resolve(AI_PKG + "HeroAiController.java")),
            "S3 旧 HeroAiController.java SHALL 删除");
        assertFalse(Files.isRegularFile(root.resolve(AI_PKG + "HeroRobotAiController.java")),
            "S3 旧 HeroRobotAiController.java SHALL 删除");
    }

    @Test
    @DisplayName("S4 规则文档与五类强制执行点 SHALL 同步 4.1.2")
    void s4_injectionPointsShallExist() throws IOException {
        String checkAll = readRepo("scripts/ci/check_all.py");
        assertTrue(checkAll.contains("[11/11] layer hygiene"),
            "S4 check_all 第 11 步 SHALL 存在（真红：删掉 SHALL FAIL）");
        assertTrue(checkAll.contains("hygiene_script"),
            "S4 check_all SHALL 校验门禁脚本存在");

        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("J1-J4"),
            "S4 config.yaml 规则注入 SHALL 存在（真红：删掉 SHALL FAIL）");
        assertTrue(config.contains("XxxConsts"), "S4 config.yaml SHALL 写明常量归位口径");

        String review = readRepo(".codebuddy/workflows/change-review.js");
        assertTrue(review.contains("检查项 19 四层架构卫生"),
            "S4 change-review 维度 SHALL 同步");

        String rule = readRepo(".codebuddy/rules/BattleSession拆分开发规则.md");
        assertTrue(rule.contains("4.1.2 四层架构卫生"),
            "S4 规则文档 SHALL 新增 4.1.2（真红：删掉 SHALL FAIL）");
        assertTrue(rule.contains("J4 transient 有效性"), "S4 规则文档 SHALL 列出四项判据");

        String principles = readRepo("openspec/architecture-principles.md");
        assertTrue(principles.contains("| 19 |"),
            "S4 架构原则检查清单 SHALL 新增第 19 项");

        String implementer = readRepo(".codebuddy/agents/java-implementer.md");
        assertTrue(implementer.contains("四层架构卫生"),
            "S4 java-implementer 检查表 SHALL 同步");
    }

    @Test
    @DisplayName("S5 批 3 游离类 SHALL 按职责补契约、pojo 经窄接口解耦")
    void s5_batch3ContractsShallBeLanded() throws IOException {
        Path root = repoRoot();

        String access = readRepo(BUFF_PKG + "BuffManagerAccess.java");
        assertFalse(access.contains("implements InBattle"),
            "S5 窄接口 SHALL NOT 声明四层契约");
        assertTrue(access.contains("boolean addBuff("),
            "S5 窄接口 SHALL 暴露 BuffManager 能力");

        String buff = readRepo(BUFF_PKG + "BuffManager.java");
        assertTrue(buff.contains("implements InBattleService, BuffManagerAccess"),
            "S5 BuffManager SHALL 按职责声明 InBattleService 并实现窄接口");
        assertFalse(buff.contains("implements InBattleDao"),
            "S5 BuffManager SHALL NOT 回退到 dao 绕路（真红：改回 dao SHALL FAIL）");

        String unit = readRepo(UNIT_PKG + "GameUnit.java");
        assertTrue(unit.contains("private BuffManagerAccess buffManager;"),
            "S5 GameUnit SHALL 经窄接口持有 BuffManager（真红：改回具体类型 SHALL FAIL）");

        String ai = readRepo(AI_PKG + "AiBehaviorService.java");
        assertTrue(ai.contains("implements InBattleService, AiBehaviorAccess"),
            "S5 AiBehaviorService SHALL 声明契约并实现窄接口");
        assertFalse(Files.isRegularFile(root.resolve(AI_PKG + "AIController.java")),
            "S5 旧 AIController.java SHALL 删除");

        String registry = readRepo(WORLD_PKG + "UnitRegistry.java");
        assertTrue(registry.contains("implements BattleUnitLookup, InBattleService"),
            "S5 UnitRegistry SHALL 与三个 Manager 同层（真红：改回 dao SHALL FAIL）");
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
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
