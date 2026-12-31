package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;

/** AI 身份随机分配回归（对齐 C++ CSBattle.cpp:60-100）。 */
@DisplayName("AI 中文名与随机头像分配")
class AiRobotIdentityServiceTest {

    @Test
    @DisplayName("同场名字来自中文表且不重复，头像来自 HeadSelect")
    void assignsUniqueChineseNamesAndHeads() {
        AiRobotNameCfgManager cfgManager = new AiRobotNameCfgManager();
        cfgManager.init();
        AiRobotIdentityService service = new AiRobotIdentityService(cfgManager, new AiRobotIdentityFactoryDao());
        Map<Integer, Integer> aiRobots = aiRobots(2, 6);

        Map<Integer, AiRobotIdentity> identities = service.assign(aiRobots);

        assertEquals(aiRobots.keySet(), identities.keySet(), "座位号集合 SHALL 逐字一致");
        Set<String> seen = new HashSet<>();
        for (AiRobotIdentity identity : identities.values()) {
            assertTrue(cfgManager.containsAiRobotName(identity.getNickname()));
            assertTrue(seen.add(identity.getNickname()), "同场名字 SHALL 不重复");
            assertTrue(cfgManager.getHeroHeadIds().contains(identity.getHeadId()));
        }
    }

    @Test
    @DisplayName("空配置表兜底为 AI 与头像 0")
    void emptyTablesFallBack() {
        AiRobotNameCfgManager cfgManager = new AiRobotNameCfgManager();
        AiRobotIdentityService service = new AiRobotIdentityService(cfgManager, new AiRobotIdentityFactoryDao());

        Map<Integer, AiRobotIdentity> identities = service.assign(aiRobots(2, 3));

        for (AiRobotIdentity identity : identities.values()) {
            assertEquals("AI", identity.getNickname());
            assertEquals(0, identity.getHeadId());
        }
    }

    @Test
    @DisplayName("32 次重试仍重复时追加 _座位号 后缀")
    void retryLimitAppendsSeatSuffix() {
        AiRobotNameCfgManager cfgManager = new AiRobotNameCfgManager();
        cfgManager.getAiRobotNames().add("唯一名字");
        cfgManager.getAiRobotNameCheck().add("唯一名字");
        cfgManager.getHeroHeadIds().add(16);
        AiRobotIdentityService service = new AiRobotIdentityService(cfgManager, new AiRobotIdentityFactoryDao());

        Map<Integer, AiRobotIdentity> identities = service.assign(aiRobots(2, 3));

        assertEquals("唯一名字", identities.get(2).getNickname());
        assertTrue(identities.get(3).getNickname().startsWith("唯一名字_3"),
            "超 32 次重试 SHALL 用座位号后缀保证唯一");
        assertEquals(16, identities.get(2).getHeadId());
    }

    @Test
    @DisplayName("真红：建战与座位表 SHALL NOT 回写 AI- 前缀或写死 0 头像")
    void noHardcodedAiIdentity() throws IOException {
        Path root = repoRoot();
        String match = Files.readString(root.resolve(
            "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java"),
            StandardCharsets.UTF_8);
        String guide = Files.readString(root.resolve(
            "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/GuideBattleCreationService.java"),
            StandardCharsets.UTF_8);
        assertFalse(match.contains("AI_ROBOT_NAME_PREFIX"));
        assertFalse(guide.contains("AI_ROBOT_NAME_PREFIX"));
        assertFalse(match.contains(".setHeadid(0)"));
        assertFalse(guide.contains(".setHeadid(0)"));
        assertTrue(match.contains("aiIdentities.get(ai.getKey())"));
        assertTrue(guide.contains("aiIdentities.get(seat).getHeadId()"));
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("central-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }

    private static Map<Integer, Integer> aiRobots(int from, int to) {
        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        for (int seat = from; seat <= to; seat++) {
            aiRobots.put(seat, 2);
        }
        return aiRobots;
    }
}
