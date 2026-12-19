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
 * 阶段 C 4.0 第二子批源码锁：SightSystem 构造参数从聚合契约拆为窄接口。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。构造签名 SHALL NOT 再声明
 * BattleCapabilityBundle，5 个能力域各由独立窄接口参数注入。
 */
@DisplayName("SightSystem 构造参数按能力域拆分")
class SightSystemConstructorNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String SIGHT_SYSTEM = MAIN + "battle/system/SightSystem.java";

    private static final String ASSEMBLER = MAIN + "battle/di/BattleGraphInitializer.java";

    @Test
    @DisplayName("runtimeObjectNarrowed：SightSystem 不再声明 BattleCapabilityBundle")
    void runtimeObjectNarrowed_sightSystemDeclaresNoAggregateContract() throws IOException {
        String source = read(SIGHT_SYSTEM);
        assertFalse(source.contains("BattleCapabilityBundle"),
            "SightSystem SHALL NOT 声明或 import 聚合契约 BattleCapabilityBundle");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：7 个窄接口构造参数齐备")
    void runtimeObjectNarrowed_sevenNarrowParametersPresent() throws IOException {
        String source = read(SIGHT_SYSTEM);
        assertTrue(source.contains("public SightSystem(BattleOutboundGateway outbound, "
            + "BattleIdentityAccess identity,"));
        assertTrue(source.contains("BattlePlayerLookup playerView, BattleConfigLookup configLookup,"));
        assertTrue(source.contains("BattleEffectChainAccess effectChain, BattlePlayerLookup playerLookup,"));
        assertTrue(source.contains("UnitRegistry unitRegistry) {"));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：字段逐字来自对应窄接口参数")
    void runtimeObjectNarrowed_fieldsComeFromNarrowParameters() throws IOException {
        String source = read(SIGHT_SYSTEM);
        assertTrue(source.contains("this.outbound = outbound;"));
        assertTrue(source.contains("this.identity = identity;"));
        assertTrue(source.contains("this.playerView = playerView;"));
        assertFalse(source.contains("this.outbound = session;"), "对称断言：SHALL NOT 再从聚合参数赋值");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：初始化阶段持有图构造的 SightSystem")
    void runtimeObjectNarrowed_assemblerInjectsSevenParameters() throws IOException {
        String source = read(ASSEMBLER);
        assertTrue(source.contains("SightSystem graphSightSystem,"),
            "批 3：视野系统 SHALL 由图构造后经初始化阶段构造参数注入");
        assertTrue(source.contains("this.sightSystem = graphSightSystem;"),
            "初始化阶段 SHALL 持有图构造的唯一视野系统实例");
        assertFalse(source.contains("new SightSystem("),
            "B1 对称断言：初始化阶段 SHALL NOT 再手工构造视野系统");
        assertTrue(source.contains("BattleEffectChainAccessImpl effectChainAccess,"),
            "批 3：GAP 承载者 SHALL 由图构造后经装配器构造参数注入");
        assertFalse(source.contains("BattleResidualCapabilityFacade"),
            "v3：万能门面 SHALL 被删除");
        assertTrue(source.contains("BattleCapabilityBundle bundle,"),
            "批 3：能力发布承载者 SHALL 由图构造后经装配器构造参数注入");
        assertTrue(read(SIGHT_SYSTEM).contains("@Inject"),
            "视野系统 SHALL 由 @Inject 构造器入图");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleSession 的这两个能力域已委托到 lookupGateway")
    void runtimeObjectNarrowed_rootFacadeDelegatesToLookupGateway() throws IOException {
        String source = read(MAIN + "battle/world/BattleCapabilityBundle.java");
        assertTrue(source.contains("return identity.getBattleId();"));
        assertTrue(source.contains("return identity.getCurrentBattleTimeMillis();"));
        assertTrue(source.contains("playerIntent.resolvePlayerGuidByHeroObjGuid("));
        assertTrue(source.contains("playerIntent.isPlayerObserver("));
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    /** 从当前工作目录向上定位仓库根。 */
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
