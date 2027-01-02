package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 10 张进程级配置表容器降级与快照替换的源码语义锁。
 *
 * <p>锁定 change demote-scene-config-registry-containers 的 S1（普通 HashMap）、
 * S2（CS 分批下发经局部快照整体替换且基线销 10 条）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("场景服配置表容器降级：源码语义锁")
class SceneConfigRegistryDemotionContractTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";
    private static final String CONFIG = MAIN + "config/";
    private static final String PROCESS = MAIN + "process/";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[] BUILD_TIME = {"AltarBornNpcConfigManager.java",
        "CommonWildMonsterConfigManager.java", "GuideBornNpcConfigManager.java",
        "GuideHurtBuildConfigManager.java", "MapBaseConfigManager.java",
        "MapObjConfigManager.java", "UserHeroConfigManager.java"};
    private static final String[] CS_PUSHED = {"config/SkillConfigManager.java",
        "process/RobotAiConfigManager.java", "process/PassiveSkillConfigManager.java"};

    @Test
    @DisplayName("S1 10 张配置表 SHALL 由普通 HashMap 持有且零并发保护")
    void s1_containersShallBePlainHashMaps() throws IOException {
        for (int i = 0; i < BUILD_TIME.length; i++) {
            String source = readRepo(CONFIG + BUILD_TIME[i]);
            assertNoConcurrentProtection(source, BUILD_TIME[i]);
            assertTrue(source.contains("private final Map<") && source.contains("new HashMap<>()"),
                BUILD_TIME[i] + " 构造期加载表字段 SHALL 保持 final 且为普通 HashMap");
        }
        for (int i = 0; i < CS_PUSHED.length; i++) {
            String path = MAIN + CS_PUSHED[i];
            String source = readRepo(path);
            assertNoConcurrentProtection(source, CS_PUSHED[i]);
            if (CS_PUSHED[i].contains("PassiveSkillConfigManager")) {
                assertTrue(source.contains("private final PassiveSkillConfigStore store;"),
                    "被动技能配置表 SHALL 经无契约存储承接（真红：回添具体 Map 字段 SHALL FAIL）");
                String storeImpl = readRepo(PROCESS + "PassiveSkillConfigStoreImpl.java");
                assertNoConcurrentProtection(storeImpl, "PassiveSkillConfigStoreImpl");
                assertTrue(storeImpl.contains("private Map<") && storeImpl.contains("new HashMap<>()"),
                    "被动技能配置存储 SHALL 由普通 HashMap 持有且零并发保护");
            } else {
                assertTrue(source.contains("private Map<") && source.contains("new HashMap<>()"),
                    CS_PUSHED[i] + " CS 下发表字段 SHALL 去掉 final 且为普通 HashMap");
            }
        }
        String skill = readRepo(CONFIG + "SkillConfigManager.java");
        String robot = readRepo(PROCESS + "RobotAiConfigManager.java");
        String passive = readRepo(PROCESS + "PassiveSkillConfigManager.java");
        assertTrue(skill.contains("public SkillConfig getSkillConfig(")
            && skill.contains("public EffectConfig getEffectConfig("), "技能配置读 API SHALL 保留");
        assertTrue(robot.contains("public List<List<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position>>"
            + " getPathVec("), "机器人 AI 配置读 API SHALL 保留");
        assertTrue(passive.contains("public PassiveSkillConfig getConfig("), "被动技能配置读 API SHALL 保留");
    }

    @Test
    @DisplayName("S2 CS 分批下发 SHALL 经快照整体替换且基线 SHALL 销 10 条")
    void s2_loadsShallSwapSnapshotsAndBaselineShrunk() throws IOException {
        String skill = readRepo(CONFIG + "SkillConfigManager.java");
        String robot = readRepo(PROCESS + "RobotAiConfigManager.java");
        String passive = readRepo(PROCESS + "PassiveSkillConfigManager.java");
        String[] sources = {skill, robot, passive};
        for (int i = 0; i < sources.length; i++) {
            assertFalse(sources[i].contains(".clear()"),
                CS_PUSHED[i] + " SHALL NOT 再原地清空字段（真红：恢复 clear SHALL FAIL）");
        }
        assertTrue(skill.contains("nextSkills = new HashMap<>()")
            && skill.contains("nextEffects = new HashMap<>(effectConfigs)")
            && skill.contains("skillConfigs = nextSkills;")
            && skill.contains("effectConfigs = nextEffects;"),
            "技能配置 load SHALL 构造局部快照后整体替换字段");
        assertTrue(skill.contains("addSkillConfigTo(") && skill.contains("registerEffectConfigTo("),
            "技能配置写 SHALL 落到局部快照辅助");
        assertTrue(robot.contains("cfgByAiType = local;") && robot.contains("pathByMapIdAndCamp = local;"),
            "机器人 AI 配置 load SHALL 以局部快照整体替换字段");
        assertTrue(passive.contains("nextConfigs = new HashMap<>(store.configs())")
            && passive.contains("store.replaceConfigs(nextConfigs);")
            && passive.contains("store.replacePassiveEffectConfigs(nextEffects);"),
            "被动技能配置 load SHALL 以局部快照整体替换无契约存储");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        String[] all = {"AltarBornNpcConfigManager.java", "CommonWildMonsterConfigManager.java",
            "GuideBornNpcConfigManager.java", "GuideHurtBuildConfigManager.java",
            "MapBaseConfigManager.java", "MapObjConfigManager.java", "UserHeroConfigManager.java",
            "SkillConfigManager.java", "RobotAiConfigManager.java", "PassiveSkillConfigManager.java"};
        for (int i = 0; i < all.length; i++) {
            assertFalse(allowlist.contains("/" + all[i] + "|"),
                all[i] + " 的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        }
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    @Test
    @DisplayName("S3 门禁判据与其余基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(OWNERSHIP_GATE);
        assertTrue(gate.contains("UNDECLARED_API"), "未登记并发 API SHALL 被拦下");
        assertTrue(gate.contains("\"STALE "), "STALE 强制销项判据 SHALL 保留");
        assertTrue(gate.contains("CONTRACT_SCOPE_CHANGED"), "契约作用域变更判据 SHALL 保留");
        assertFalse(readRepo(SCOPE_ALLOWLIST).contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static void assertNoConcurrentProtection(String source, String label) {
        assertFalse(source.contains("ConcurrentHashMap"), label + " SHALL NOT 残留并发容器");
        assertFalse(source.contains("Collections.synchronizedList"), label + " SHALL NOT 残留同步列表");
    }

    private static void assertEqualsCount(String allowlist, int expected, String label, String... markers) {
        long count = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("#")) {
                continue;
            }
            for (int j = 0; j < markers.length; j++) {
                if (line.contains(markers[j])) {
                    count++;
                    break;
                }
            }
        }
        assertTrue(count == expected, label + " SHALL 为 " + expected + " 条，实测 " + count);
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
