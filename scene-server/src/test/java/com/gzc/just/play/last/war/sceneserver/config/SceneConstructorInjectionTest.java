package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.handler.AskSelectHeroHandler;

/**
 * Requirement：scene 进程级对象 SHALL 由显式工厂按依赖构造注入，字段上 SHALL NOT 残留
 * 无注入来源的 {@code @Inject}；{@code miniBattleObjNum} SHALL 从启动配置精确注入。
 *
 * <p>对应 change scene-constructor-injection 的 spec delta 三个 Scenario：
 * S1 字段 @Inject 清零且 45 个类具备无参与带参构造器；
 * S2 工厂 / 启动壳按依赖传参且缺口措辞清零；
 * S3 配置值精确注入且工厂产出对象持有真实依赖。
 */
class SceneConstructorInjectionTest {

    /** 45 个由显式工厂构造、已补构造注入的进程级类。 */
    private static final String[] INJECTED_CLASSES = {
        "RobotAiConfigManager", "BattleSpecialActionAppService", "BattleCombatAppService",
        "BattleEntryAppService", "BattleGoodsService", "BattlePhaseAppService",
        "BattleRecoveryAppService", "BattleService", "BattleCommandExecutor", "ShopConfigManager",
        "SkillConfigManager", "UnitConfigManager", "GateServerHandler", "AskSelectHeroHandler",
        "AskTrySelectHeroHandler", "CreateBattleHandler", "GSUserOfflineHandler",
        "NotifyGoodsCfgListHandler", "NotifyHeroCfgListHandler", "NotifyNPCCfgListHandler",
        "NotifyNewSkillCfgListHandler", "NotifyOBUserHandler",
        "NotifyPassitiveEffectBloodSeekCfgListHandler", "NotifyPassitiveEffectReboundCfgListHandler",
        "NotifyPassitiveEffectReliveCfgListHandler", "NotifyPassitiveSkillCfgListHandler",
        "NotifyRobotAICfgListHandler", "NotifyRobotAIPathCfgListHandler",
        "NotifySkillModelAccountCfgCfgListHandler", "NotifySkillModelBufCfgListHandler",
        "NotifySkillModelEmitCfgListHandler", "NotifySkillModelLeadingCfgListHandler",
        "NotifySkillModelLinkCfgListHandler", "NotifySkillModelMoveCfgListHandler",
        "NotifySkillModelPurificationCfgListHandler", "NotifySkillModelRangeCfgListHandler",
        "NotifySkillModelSummonCfgListHandler", "NotifySkillModelSwitchCfgListHandler",
        "NotifyUserNetInfoChangeHandler", "NotifyUserOfflineHandler", "NotifyUserOnlineHandler",
        "ReportGCMsgHandler", "PassiveSkillConfigManager", "BattleMessageRoutingService",
        "BattleMessageService"
    };

    private static final String[] FACTORY_FILES = {
        "SceneServiceConfiguration.java", "SceneMiscConfiguration.java",
        "SceneRuntimeConfiguration.java", "SceneConfigManagerConfiguration.java",
        "SceneHandlerConfiguration.java"
    };

    /** 这三个 handler 本身无依赖，允许保持无参工厂调用。 */
    private static final Set<String> NO_ARG_HANDLERS = Set.of(
        "finishBattleResponseHandler", "notifySsGameSwitchHandler", "gsToSsHeartbeatHandler");

    private static final String[] FORBIDDEN_WORDING = {
        "决策 10", "无注入来源", "登记后续 change 补构造注入"
    };

    @Test
    void scenarioS1_noFieldInjectAndConstructorsPresent() throws IOException {
        Path root = mainRoot();
        List<Path> javaFiles = javaFiles(root);
        // 全库字段型 @Inject 清零（构造器 @Inject 属于 Dagger 图，不算缺口）
        int fieldInject = 0;
        for (Path p : javaFiles) {
            fieldInject += countFieldInject(read(p));
        }
        assertEquals(0, fieldInject, "field-level @Inject must be eliminated in src/main");

        Set<String> names = new HashSet<>();
        for (String c : INJECTED_CLASSES) {
            names.add(c);
        }
        int checked = 0;
        for (Path p : javaFiles) {
            String cls = p.getFileName().toString().replace(".java", "");
            if (!names.contains(cls)) {
                continue;
            }
            String src = read(p);
            assertFalse(hasInjectAnnotation(src),
                "field @Inject must be removed: " + cls);
            assertTrue(src.contains("public " + cls + "()"),
                "no-arg constructor for historical tests missing: " + cls);
            assertTrue(hasParameterizedConstructor(src, cls),
                "dependency constructor missing: " + cls);
            checked++;
        }
        assertEquals(INJECTED_CLASSES.length, checked,
            "all injected classes must be found under src/main");
    }

    @Test
    void scenarioS2_factoriesAndBootstrapPassDependencies() throws IOException {
        Path cfgDir = mainRoot().resolve("com/gzc/just/play/last/war/sceneserver/config");
        StringBuilder factories = new StringBuilder();
        for (String f : FACTORY_FILES) {
            factories.append(read(cfgDir.resolve(f)));
        }
        // 45 个类在工厂里 SHALL NOT 以无参形式 new
        String classAlt = String.join("|", INJECTED_CLASSES);
        Pattern noArgNew = Pattern.compile("new\\s+(" + classAlt + ")\\s*\\(\\s*\\)");
        Matcher m = noArgNew.matcher(factories);
        List<String> noArgHits = new ArrayList<>();
        while (m.find()) {
            noArgHits.add(m.group(1));
        }
        assertTrue(noArgHits.isEmpty(),
            "factory must not construct injected class with no-arg new: " + noArgHits);

        String bootstrap = read(mainRoot().resolve(
            "com/gzc/just/play/last/war/sceneserver/bootstrap/SceneRuntimeBootstrap.java"));
        assertTrue(bootstrap.contains("new SceneProcessConfig(miniBattleObjNum)"),
            "miniBattleObjNum must be injected into SceneProcessConfig");
        assertTrue(bootstrap.contains("lastwar.battle.mini-battle-obj-num"),
            "miniBattleObjNum must be read from ServerConfig.xml");
        assertTrue(bootstrap.contains("gateServerHandler"),
            "gateServerHandler instance must be reused");

        // handlers 里只允许三个无依赖 handler 保持无参调用
        Matcher noArgHandler = Pattern.compile("handlerFactory\\.(\\w+)\\s*\\(\\s*\\)")
            .matcher(bootstrap);
        while (noArgHandler.find()) {
            assertTrue(NO_ARG_HANDLERS.contains(noArgHandler.group(1)),
                "unexpected no-arg handler factory call: " + noArgHandler.group(1));
        }

        for (Path p : javaFiles(mainRoot())) {
            String src = read(p);
            for (String w : FORBIDDEN_WORDING) {
                assertFalse(src.contains(w),
                    "gap wording remains in " + p.getFileName() + ": " + w);
            }
        }
    }

    @Test
    void scenarioS3_configValuePreciseAndFactoryHoldsRealDependencies() throws Exception {
        assertEquals(112L, new SceneProcessConfig(112L).getMiniBattleObjNum(),
            "miniBattleObjNum must be injected precisely");
        assertEquals(0L, new SceneProcessConfig().getMiniBattleObjNum(),
            "no-arg constructor keeps default 0 for historical tests");

        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        SkillConfigManager skill = new SceneConfigManagerConfiguration().skillConfigManager(codec);
        assertSame(codec, field(skill, "codec"), "factory must pass codec into SkillConfigManager");

        EnhancedBattleSessionManager enhanced = mock(EnhancedBattleSessionManager.class);
        AskSelectHeroHandler handler =
            new SceneHandlerConfiguration().askSelectHeroHandler(enhanced);
        assertSame(enhanced, field(handler, "enhancedBattleSessionManager"),
            "factory must pass EnhancedBattleSessionManager into handler");

        GateServerManager gate = mock(GateServerManager.class);
        BattlePhaseDurationConfig durations = new BattlePhaseDurationConfig();
        HeroBirthConfigManager heroBirth = new HeroBirthConfigManager();
        BattleHeroTypeAssigner assigner = mock(BattleHeroTypeAssigner.class);
        com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager unitConfig =
            new com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager();
        BattleService battle = new SceneServiceConfiguration()
            .battleService(durations, heroBirth, enhanced, gate, assigner, unitConfig);
        assertSame(durations, field(battle, "battlePhaseDurations"));
        assertSame(heroBirth, field(battle, "heroBirthConfig"));
        assertSame(enhanced, field(battle, "enhancedBattleSessionManager"));
        assertSame(gate, field(battle, "gateServerManager"));
        assertSame(assigner, field(battle, "heroTypeAssigner"));
    }

    private static int countFieldInject(String src) {
        String[] lines = src.replace("\r\n", "\n").split("\n");
        int n = 0;
        for (int i = 0; i < lines.length; i++) {
            String s = lines[i].stripLeading();
            if (!s.startsWith("@Inject") || s.startsWith("*")) {
                continue;
            }
            int j = i + 1;
            while (j < lines.length) {
                String t = lines[j].trim();
                if (t.isEmpty() || t.startsWith("@") || t.startsWith("//")
                    || t.startsWith("*") || t.startsWith("/*")) {
                    j++;
                    continue;
                }
                break;
            }
            String decl = j < lines.length ? lines[j].trim() : "";
            String cls = classNameOf(src);
            if (!decl.startsWith(cls + "(") && !decl.contains(" " + cls + "(")) {
                n++;
            }
        }
        return n;
    }

    private static boolean hasInjectAnnotation(String src) {
        for (String line : src.replace("\r\n", "\n").split("\n")) {
            String s = line.stripLeading();
            if (s.startsWith("@Inject") && !s.startsWith("*")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasParameterizedConstructor(String src, String cls) {
        for (String line : src.replace("\r\n", "\n").split("\n")) {
            String s = line.trim();
            if (s.startsWith("public " + cls + "(") && !s.startsWith("public " + cls + "()")) {
                return true;
            }
        }
        return false;
    }

    private static String classNameOf(String src) {
        Matcher m = Pattern.compile("(?:class|interface|enum)\\s+(\\w+)").matcher(src);
        return m.find() ? m.group(1) : "";
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = findField(target.getClass(), name);
        assertNotNull(f, "field missing: " + name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> cur = type;
        while (cur != null) {
            try {
                return cur.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        List<Path> out = new ArrayList<>();
        try (var stream = Files.walk(root)) {
            for (Path p : stream.toList()) {
                if (p.toString().endsWith(".java")) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private static String read(Path p) throws IOException {
        return Files.readString(p);
    }

    private static Path mainRoot() {
        Path cwd = Paths.get("").toAbsolutePath();
        Path direct = cwd.resolve("src/main/java");
        if (Files.isDirectory(direct)) {
            return direct;
        }
        Path nested = cwd.resolve("scene-server/src/main/java");
        if (Files.isDirectory(nested)) {
            return nested;
        }
        Path cur = cwd;
        for (int i = 0; i < 5 && cur != null; i++) {
            Path cand = cur.resolve("scene-server/src/main/java");
            if (Files.isDirectory(cand)) {
                return cand;
            }
            cur = cur.getParent();
        }
        throw new IllegalStateException("cannot locate scene-server/src/main/java from " + cwd);
    }
}
