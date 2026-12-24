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
 * change migrate-residual-battle-business 验收：三个残留业务实现体已迁到承载者，
 * 根对象只保留单行委托与 accessor，业务实现体 SHALL NOT 在 BattleSession 里回潮。
 */
@DisplayName("残留业务实现体迁移验收")
class ResidualBusinessMigrationTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";
    private static final String ASSIST_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleHeroAssistService.java";
    private static final String SIGHT_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleSightRegistrationService.java";
    private static final String COMMAND_ACCESS_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCommandAccessImpl.java";

    private static final String ASSEMBLER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java";

    /** 助攻业务实现体的关键 token：根对象 SHALL NOT 保留，承载者 SHALL 持有。 */
    private static final String[] ASSIST_BODY_TOKENS = {
        "GSToGC.HeroAssist.newBuilder()", "setAssist(", "playerBattleStatsProvider.apply("};

    @Test
    @DisplayName("addHeroAssist：根对象只委托，业务实现体在承载者")
    void addHeroAssist_rootDelegatesAndCarrierHoldsBody() throws IOException {
        String session = read(SESSION_REL);
        String carrier = read(ASSIST_REL);
        assertFalse(session.contains("heroAssistService.addHeroAssist(heroObjGuid);"),
            "B3：能力委托壳 SHALL 随真正瘦身删除");
        assertTrue(session.contains("public BattleHeroAssistService heroAssistService() {"),
            "根对象 SHALL 暴露承载者 accessor");
        for (String token : ASSIST_BODY_TOKENS) {
            assertFalse(session.contains(token),
                "根对象 SHALL NOT 保留 addHeroAssist 业务实现体 " + token);
            assertTrue(carrier.contains(token),
                "承载者 SHALL 持有 addHeroAssist 业务实现体 " + token);
        }
    }

    @Test
    @DisplayName("视野注册：根对象只委托，SightSystem 调用在承载者")
    void sightRegistration_rootDelegatesAndCarrierHoldsBody() throws IOException {
        String session = read(SESSION_REL);
        String carrier = read(SIGHT_REL);
        String coordinator = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/manager/BattleLifecycleCoordinator.java");
        assertTrue(coordinator.contains("sightRegistrationService.addAllPlayersToSight();"));
        String commandAccess = read(COMMAND_ACCESS_REL);
        assertTrue(commandAccess.contains("sightRegistrationService.addUserToSightForReconnect(playerGuid);"));
        assertTrue(session.contains("public BattleSightRegistrationService sightRegistrationService() {"));
        assertFalse(session.contains("sightSystem.addUserToSight("),
            "根对象 SHALL NOT 直接调用 sightSystem.addUserToSight");
        assertEquals(2, count(carrier, "sightSystem.addUserToSight("),
            "承载者 SHALL 持有 2 处视野注册实现");
    }

    @Test
    @DisplayName("装配器各创建唯一承载者实例")
    void carriers_singleInstanceEach() throws IOException {
        String assembler = read(ASSEMBLER_REL);
        assertEquals(1, count(assembler, "this.heroAssistService = graphBattleHeroAssistService;"));
        assertEquals(1, count(assembler, "this.sightRegistrationService = graphBattleSightRegistrationService;"));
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
