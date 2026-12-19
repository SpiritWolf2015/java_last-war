package com.gzc.just.play.last.war.sceneserver.battle.world;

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
 * 阶段 C shrink-battle-session-facade B4 验收：13 个普通查询委托 getter 已迁出根对象。
 *
 * <p>含 5 个零调用点死代码 getter（直接删）与 8 个有调用点的委托 getter
 * （调用方改走承载者 accessor）。getPlayerRegistry（134 测试调用）与 4 个 mock 场景
 * 相关 getter（getRandomSeed / getQueueSize / isRunning / getProcessingThread）
 * 留后续批次，本锁不覆盖。
 */
@DisplayName("B4 普通查询 getter 迁移验收")
class QueryGetterMigrationTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String[] MIGRATED = {
        "isPlayerAi", "getAroundFreePos", "getAllHeroRuntimes", "getPlayerCount", "getPlayers",
        "isStaticBlockedAt", "isDynamicBlockedAt", "getCreateTime",
        "getGuideBattleEventRuleIfPresent"};

    /** getRandomSeed / getQueueSize / isRunning / getProcessingThread 因 mock 场景保留为兼容壳。 */
    private static final String[] RETAINED = {
        "getRandomSeed", "getQueueSize", "isRunning", "getProcessingThread"};

    @Test
    @DisplayName("queryGetterMigrated：13 个查询 getter 已从根对象声明中删除")
    void queryGetterMigrated_rootHasNoMigratedGetters() throws IOException {
        String source = read(SESSION_REL);
        for (String name : MIGRATED) {
            assertFalse(source.contains(" " + name + "("),
                name + " SHALL NOT 作为方法声明留在 BattleSession（B4 已迁出）");
        }
    }

    @Test
    @DisplayName("queryGetterMigrated：4 个 mock 场景 getter 保留为兼容壳")
    void queryGetterMigrated_mockScenarioGettersRetained() throws IOException {
        String source = read(SESSION_REL);
        for (String name : RETAINED) {
            assertTrue(source.contains(" " + name + "("),
                name + " SHALL 保留（mock session 场景依赖其默认返回值）");
        }
    }

    @Test
    @DisplayName("queryGetterMigrated：承载者 accessor 已暴露")
    void queryGetterMigrated_accessorsExposed() throws IOException {
        String source = read(SESSION_REL);
        for (String acc : new String[] {"spaceService()", "runtimeState()",
            "playerMembershipService()"}) {
            assertTrue(source.contains("public "), "源码非空");
            assertTrue(source.contains(acc + " {") || source.contains(acc + "{"),
                acc + " accessor SHALL 暴露供调用方使用");
        }
        assertFalse(source.contains("public BattleConfigLookupImpl configLookup"),
            "7.2：配置承载者 SHALL 由图出口 configLookupImpl() 注入，根对象不再暴露 accessor");
        assertFalse(source.contains("public BattleHurtRuleService hurtRuleService()"),
            "批 4：受击规则服务 SHALL 由图出口注入，根对象不再暴露 accessor");
        assertFalse(source.contains("public BattleNotifyService notifyService()"),
            "批 4：通知服务 SHALL 由图出口注入，根对象不再暴露 accessor");
    }

    @Test
    @DisplayName("queryGetterMigrated：调用方零残留 session.<已迁 getter> 直调")
    void queryGetterMigrated_callSitesUseCarrier() throws IOException {
        Path root = repoRoot();
        String[] prod = {
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleSpecialActionAppService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsService.java"};
        int direct = 0;
        for (String rel : prod) {
            String src = Files.readString(root.resolve(rel), StandardCharsets.UTF_8);
            for (String name : MIGRATED) {
                direct += count(src, "session." + name + "(");
            }
        }
        assertTrue(direct == 0, "生产调用方 SHALL NOT 再从 session 直调已迁 getter");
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
