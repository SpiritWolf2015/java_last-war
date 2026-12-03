package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C shrink-battle-session-facade B6 验收：契约终态。
 *
 * <p>{@code BattleSession} 只直接 implements {@code BattleContextView}；
 * 其余 12 个窄接口的方法全部由 {@code BattleContextView → BattleUnitContext}
 * 间接继承（实测 188 方法全覆盖），对外方法集合逐字不变。
 */
@DisplayName("B6 契约终态验收")
class ContractTerminalStateTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    @Test
    @DisplayName("contractTerminal：根对象只直接 implements BattleContextView")
    void contractTerminal_onlyAggregateDirectly() {
        Class<?>[] direct = BattleSession.class.getInterfaces();
        assertEquals(1, direct.length,
            "B6 终态：BattleSession SHALL 只直接 implements 1 个接口");
        assertEquals(BattleContextView.class, direct[0],
            "该唯一接口 SHALL 是 BattleContextView 聚合契约");
    }

    @Test
    @DisplayName("contractTerminal：聚合契约仍发布全部 188 方法")
    void contractTerminal_aggregateKeepsAllMethods() {
        assertTrue(BattleContextView.class.getMethods().length >= 188,
            "BattleContextView SHALL 仍发布全量能力方法（含 Object 方法的 213 个反射方法）");
        assertTrue(BattleUnitContext.class.isAssignableFrom(BattleContextView.class),
            "BattleContextView SHALL 继承 BattleUnitContext（单位能力访问链）");
        assertTrue(BattleContextView.class.isAssignableFrom(BattleSession.class),
            "BattleSession SHALL 仍可向上转型为 BattleContextView");
    }

    @Test
    @DisplayName("contractTerminal：12 个窄接口方法全在聚合契约中可达")
    void contractTerminal_twelveInterfacesReachable() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertTrue(source.contains("public class BattleSession implements BattleContextView {"),
            "根对象声明 SHALL 收敛为单一聚合契约");
        for (String iface : new String[] {"BattleUnitLookup", "BattlePlayerLookup",
            "BattleOutboundGateway", "BattleNotifyGateway", "BattleUnitSpaceLookup",
            "BattlePlayerIntentLookup", "BattleEffectChainAccess", "BattleIdentityAccess",
            "BattleMessageGateway", "BattleGuideAccess", "BattleLifecycleAccess",
            "BattleRobotSkillMemoryAccess"}) {
            Class<?> clazz;
            try {
                clazz = Class.forName("com.gzc.just.play.last.war.sceneserver.battle.world." + iface);
            } catch (ClassNotFoundException e) {
                throw new AssertionError(iface + " not found", e);
            }
            assertTrue(clazz.isAssignableFrom(BattleContextView.class),
                iface + " SHALL 由聚合契约间接覆盖（父接口.isAssignableFrom(子接口)）");
        }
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
