package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C shrink-battle-session-facade B2 验收：9 个 notifyService 单行委托壳已迁出根对象。
 *
 * <p>锁定三件事：① 根对象不再声明这 9 个方法；② 承载者 BattleNotifyService 仍提供同签名；
 * ③ 调用点改走 {@code session.getCapabilityBundle().getNotifyService().xxx(...)} 且 Mockito 场景不再 verify 根对象。
 */
@DisplayName("B2 通知发送壳迁移验收")
class NotifyShellMigrationTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String COMMAND_ACCESS_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCommandAccessImpl.java";

    private static final Set<String> MIGRATED = Set.of(
        "notifySkillModelEmitDestroy", "notifySkillModelEmitTurn",
        "notifySkillModelRangeEndInSpecialSight", "notifySkillModelSummonEffect",
        "notifyGoodsInfoChanged", "notifyFuryValueChanged", "notifyHeroRebornTimes",
        "notifyHeroReborn", "notifyBuyRebornSuccess");

    @Test
    @DisplayName("notifyShellMigrated：根对象零残留 9 个委托壳")
    void notifyShellMigrated_rootHasNoShell() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        Set<String> rootMethods = Arrays.stream(BattleSession.class.getDeclaredMethods())
            .map(Method::getName)
            .collect(Collectors.toSet());

        for (String name : MIGRATED) {
            assertFalse(rootMethods.contains(name), name + " SHALL NOT 留在 BattleSession（B2 已迁出）");
            assertFalse(source.contains("public void " + name + "("),
                name + " SHALL NOT 在根对象源码残留声明");
        }
    }

    @Test
    @DisplayName("notifyShellMigrated：notifyService() accessor 暴露承载者")
    void notifyShellMigrated_accessorExposed() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertFalse(source.contains("public BattleNotifyService notifyService() {"),
            "批 4：通知服务 SHALL 由图出口注入，根对象不再暴露 accessor");
        String carrier = Files.readString(repoRoot().resolve(COMMAND_ACCESS_REL), StandardCharsets.UTF_8);
        assertTrue(carrier.contains("notifyService.notifyHeroRebornTimes("),
            "B4：通知发送实现 SHALL 由战斗命令入口承载者持有");
    }

    @Test
    @DisplayName("notifyShellMigrated：调用点不再从根对象调这 9 个方法")
    void notifyShellMigrated_callSitesUseCarrier() throws IOException {
        Path root = repoRoot();
        int directCalls = 0;
        for (String rel : new String[] {
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleSpecialActionAppService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleRecoveryAppService.java"}) {
            String source = Files.readString(root.resolve(rel), StandardCharsets.UTF_8);
            for (String name : MIGRATED) {
                directCalls += count(source, "session." + name + "(");
            }
        }
        assertEquals(0, directCalls, "调用方 SHALL NOT 再从 session 直接调已迁出的壳方法");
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
