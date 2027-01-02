package com.gzc.just.play.last.war.common.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 四层架构卫生的源码语义锁（Scenario S1~S5）。
 *
 * <p>锁定「J1~J4 四项判据与自测接入」「纯全量硬门禁无基线」「Hero 试点落点」
 * 「规则文档与五类强制注入点已同步」「批 3 游离类契约与 pojo 窄接口解耦」
 * 「J9 子域不得持有战斗根对象的判据、真红与注入点」。
 * CI 全量扫描由 check_layer_hygiene.py 承担，本测试只锁源码形态，
 * 防止门禁被改空或试点被回退。
 */
@DisplayName("四层架构卫生：判据 / 纯全量硬门禁 / Hero 试点 / 注入点 / 批 3 落点（S1~S5）")
class LayerHygieneContractTest {

    private static final String GATE = "scripts/ci/check_layer_hygiene.py";

    private static final String ALLOWLIST = "scripts/ci/layer_hygiene_allowlist.txt";

    private static final String AI_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/";

    private static final String SYSTEM_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/";

    private static final String UNIT_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/";

    private static final String BUFF_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/buff/";

    private static final String PROCESS_PKG =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/";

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
        assertTrue(gate.contains("def evaluate("),
            "S1 SHALL 有纯全量违规判定（违规即阻断）");
        assertTrue(gate.contains("def load_allowlist("),
            "Scenario H5 J1~J4 保持纯全量硬门禁，仅 J5 存量由临时基线登记（真红：删基线 SHALL FAIL）");
        assertTrue(gate.contains("STALE"),
            "Scenario H5 基线 SHALL 有 STALE 强制销项（真红：删销项 SHALL FAIL）");
    }

    @Test
    @DisplayName("S6 门禁 SHALL 含 J5 隐性反向依赖判据与真红自测（Scenario H3 / H5）")
    void s6_hiddenLayerDependencyGate() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("def hidden_upper_interfaces("),
            "Scenario H3 J5 SHALL 解析窄接口背后实现类的层次（真红：删函数 SHALL FAIL）");
        assertTrue(gate.contains("if contracts & {\"Pojo\", \"Dao\"}"),
            "Scenario H3 J5 SHALL 只拦 pojo / dao 的隐性上层依赖（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("J5_POJO_HIDDEN_SERVICE_TRUE_RED"),
            "Scenario H3 自测 SHALL 含「pojo 持有 service 实现的窄接口报红」真红断言");
        assertTrue(gate.contains("J5_SAME_LAYER_INTERFACE_GREEN"),
            "Scenario H3 自测 SHALL 含「同层窄接口报绿」断言");
        assertTrue(gate.contains("J5_MARKER_CONTRACT_NOT_NARROW"),
            "Scenario H3 标记契约接口 SHALL NOT 被当成层间窄接口");
        assertTrue(gate.contains("field_counts"),
            "Scenario H5 J5 基线 SHALL NOT 可扩：字段数只减不增（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("STALE"),
            "Scenario H5 J5 基线 SHALL 有 STALE 销项（真红：删销项 SHALL FAIL）");
    }

    @Test
    @DisplayName("S7（Scenario S1~S3）J9 SHALL 拦截 InBattle 契约类持有 BattleSession 根对象并挂到执行点")
    void s7_battleRootDependencyGate() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("def resolve_battle_contract("),
            "S7 J9 SHALL 沿继承链判定 InBattle 契约族（真红：删函数 SHALL FAIL）");
        assertTrue(gate.contains("violations[rel].add(\"J9\")"),
            "S7 J9 SHALL 检出根对象字段（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("J9_ROOT_FIELD_TRUE_RED"),
            "S7 自测 SHALL 含契约类持有根对象的具名真红");
        assertTrue(gate.contains("J9_UNDECLARED_TRUE_RED"),
            "S7 新违规 SHALL 直接报 VIOLATION（真红：删真红 SHALL FAIL）");
        assertTrue(gate.contains("J9_PURE_GATE_TRUE_RED"),
            "S7 J9 SHALL NOT 被 J5 基线放行（真红：把 J9 加回软判据集合 SHALL FAIL）");
        assertTrue(gate.contains("J9_NO_BASELINE_GATE_GREEN")
            && gate.contains("J9_EVALUATE_HAS_NO_J9_BASELINE_PARAM")
            && gate.contains("J9_GATE_HAS_NO_BASELINE_LOAD"),
            "S7 自测 SHALL 锁定无基线形态（真红：恢复基线读取 SHALL FAIL）");
        assertFalse(gate.contains("def load_j9_allowlist(") || gate.contains("J9_ALLOWLIST_NAME"),
            "S7 J9 SHALL 无基线读取与销项分支");

        Path root = repoRoot();
        assertFalse(Files.exists(root.resolve("scripts/ci/layer_hygiene_j9_allowlist.txt")),
            "S7 J9 存量基线 SHALL 已删除（真红：恢复文件 SHALL FAIL）");

        String rule = readRepo(".codebuddy/rules/BattleSession拆分开发规则.md");
        assertTrue(rule.contains("J9 子域"),
            "S7 规则文档 4.1.2 SHALL 列出 J9 判据（真红：删条款 SHALL FAIL）");
        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("J9 is new"),
            "S7 config.yaml SHALL 注入 J9 口径（真红：删注入 SHALL FAIL）");
        String review = readRepo(".codebuddy/workflows/change-review.js");
        assertTrue(review.contains("J9"),
            "S7 change-review 评审维度 SHALL 覆盖 J9（真红：删维度 SHALL FAIL）");
    }

    @Test
    @DisplayName("S2 J5 存量基线 SHALL 只减不增、改动文件不放行、STALE 强制销项")
    void s2_allowlistMechanism() throws IOException {
        Path root = repoRoot();
        assertTrue(Files.isRegularFile(root.resolve(ALLOWLIST)),
            "Scenario H5 J5 存量基线 SHALL 登记（真红：删文件 SHALL FAIL）");
        String gate = readRepo(GATE);
        assertTrue(gate.contains("load_allowlist"),
            "Scenario H5 门禁 SHALL 读取基线");
        assertTrue(gate.contains("field_counts"),
            "Scenario H5 基线 SHALL 按 J5 字段数只减不增判定（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("STALE"),
            "Scenario H5 门禁 SHALL 保留 STALE 销项");
        assertTrue(gate.contains("VIOLATION"),
            "S2 门禁 SHALL 直接报违规并阻断");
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

        String utils = readRepo(SYSTEM_PKG + "HeroAiStateService.java");
        assertEquals(15, countOccurrences(utils, "public void "),
            "S3 HeroAiStateService SHALL 承载 15 个迁出方法（实例方法，经 DI 注入）");
        assertFalse(utils.contains("public static"),
            "S3 HeroAiStateService SHALL NOT 保留静态纯函数");
        assertTrue(readRepo(AI_PKG + "AiBehaviorConsts.java").contains("AI_TICK_INTERVAL_MS"),
            "S3 AI_TICK_INTERVAL_MS SHALL 迁到 AiBehaviorConsts");

        assertFalse(Files.isRegularFile(root.resolve(AI_PKG + "HeroAiController.java")),
            "S3 旧 HeroAiController.java SHALL 删除");
        assertFalse(Files.isRegularFile(root.resolve(AI_PKG + "HeroRobotAiController.java")),
            "S3 旧 HeroRobotAiController.java SHALL 删除");
    }

    @Test
    @DisplayName("S4 规则文档与五类强制执行点 SHALL 同步 4.1.2")
    void s4_injectionPointsShallExist() throws IOException {
        String checkAll = readRepo("scripts/ci/check_all.py");
        assertTrue(checkAll.contains("[11/20] layer hygiene"),
            "S4 check_all 第 11 步 SHALL 存在（真红：删掉 SHALL FAIL）");
        assertTrue(checkAll.contains("hygiene_script"),
            "S4 check_all SHALL 校验门禁脚本存在");

        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("J1-J5"),
            "S4 config.yaml 规则注入 SHALL 存在（真红：删掉 SHALL FAIL）");
        assertTrue(config.contains("XxxConsts"), "S4 config.yaml SHALL 写明常量归位口径");
        assertTrue(config.contains("J5 is new"),
            "Scenario H3 config.yaml SHALL 注入 J5 隐性反向依赖口径（真红：删掉 SHALL FAIL）");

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

        String buff = readRepo(BUFF_PKG + "UnitBuffState.java");
        assertTrue(buff.contains("implements BuffManagerAccess"),
            "S5 运行期状态载体 SHALL 实现窄接口");
        assertFalse(buff.contains("implements InBattle"),
            "S5 运行期状态载体 SHALL NOT 声明四层契约（真红：加回契约 SHALL FAIL）");
        assertFalse(Files.isRegularFile(root.resolve(BUFF_PKG + "BuffManager.java")),
            "S5 旧 BuffManager.java SHALL 删除");
        String factory = readRepo(WORLD_PKG + "BuffManagerFactory.java");
        assertTrue(factory.contains("implements InBattleService"),
            "S5 增益状态载体工厂 SHALL 按职责声明 InBattleService");

        String unit = readRepo(UNIT_PKG + "GameUnit.java");
        assertFalse(unit.contains("private BuffManagerAccess buffManager;"),
            "Scenario L3 GameUnit SHALL NOT 再持有能力域窄接口字段（真红：加回字段 SHALL FAIL）");
        assertTrue(unit.contains("implements InBattlePojo"),
            "Scenario L3 GameUnit SHALL 保持 pojo 层声明");

        String ai = readRepo(PROCESS_PKG + "AiBehaviorService.java");
        assertTrue(ai.contains("implements ProcessService, AiBehaviorAccess"),
            "S5 AiBehaviorService SHALL 声明进程级契约并实现窄接口");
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
