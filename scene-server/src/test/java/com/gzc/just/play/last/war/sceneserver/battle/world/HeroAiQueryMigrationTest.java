package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 阶段 C shrink-battle-session-facade B5 验收：7 个英雄 AI 查询方法
 * 已整体迁到 {@code BattleHeroAiQueryService}，根对象只留 accessor 与委托调用。
 */
@DisplayName("B5 英雄 AI 查询链迁移验收")
class HeroAiQueryMigrationTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";
    private static final String CARRIER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleHeroAiQueryService.java";

    private static final String[] MIGRATED = {
        "resolveHeroUnit", "resolveHeroAi", "resolveRobotAi", "getHeroAi",
        "isChasingSkill", "isMovingByPath", "isStandAttacking"};

    @Test
    @DisplayName("heroAiQueryMigrated：根对象零残留 7 个 AI 查询方法声明")
    void heroAiQueryMigrated_rootHasNoAiQueries() throws IOException {
        String source = read(SESSION_REL);
        for (String name : MIGRATED) {
            assertFalse(source.contains(" " + name + "("),
                name + " SHALL NOT 作为方法声明留在 BattleSession（B5 已迁出）");
        }
    }

    @Test
    @DisplayName("heroAiQueryMigrated：承载者持有完整查询链")
    void heroAiQueryMigrated_carrierHoldsQueryChain() throws IOException {
        String carrier = read(CARRIER_REL);
        for (String name : MIGRATED) {
            assertTrue(carrier.contains(name + "("), name + " SHALL 由承载者提供");
        }
        assertTrue(carrier.contains("public BattleHeroAiQueryService("),
            "承载者 SHALL 有公开构造器供装配器创建");
    }

    @Test
    @DisplayName("heroAiQueryMigrated：根对象暴露 accessor 并委托内部调用")
    void heroAiQueryMigrated_rootDelegates() throws IOException {
        String source = read(SESSION_REL);
        assertTrue(source.contains("public BattleHeroAiQueryService heroAiQueryService() {"));
        assertTrue(source.contains("heroAiQueryService.resolveHeroAi("),
            "根对象内部对 AI 链的调用 SHALL 改走承载者");
    }

    @Test
    @DisplayName("heroAiQueryMigrated：装配器创建唯一承载者实例")
    void heroAiQueryMigrated_singleCarrierInstance() throws IOException {
        String assembler = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java");
        assertEquals(1, count(assembler, "public BattleHeroAiQueryService heroAiQueryService;"));
        assertEquals(1, count(assembler, "this.heroAiQueryService = graphBattleHeroAiQueryService;"));
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while ((from = source.indexOf(token, from)) >= 0) {
            total++;
            from += token.length();
        }
        return total;
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
