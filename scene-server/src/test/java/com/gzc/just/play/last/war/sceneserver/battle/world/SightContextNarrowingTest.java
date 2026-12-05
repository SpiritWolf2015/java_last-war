package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

/**
 * 阶段 C 4.0 第一子批源码锁：SightContext 按能力域收窄，不再声明聚合契约。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。本批只覆盖 SightContext，
 * 其余运行时对象待后续子批完成后由 RuntimeObjectContextNarrowingTest 统一验收。
 */
@DisplayName("SightContext 按能力域收窄")
class SightContextNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String SIGHT_CONTEXT = MAIN + "sight/api/SightContext.java";

    @Test
    @DisplayName("runtimeObjectNarrowed：SightContext 不再声明 BattleCapabilityBundle 字段或参数")
    void runtimeObjectNarrowed_sightContextDeclaresNoAggregateContract() throws IOException {
        String source = read(SIGHT_CONTEXT);
        assertFalse(source.contains("BattleCapabilityBundle"),
            "SightContext SHALL NOT 声明或 import 聚合契约 BattleCapabilityBundle");
        assertTrue(source.contains("private final BattlePlayerLookup playerLookup;"));
        assertTrue(source.contains("private final BattleConfigLookup configLookup;"));
        assertTrue(source.contains("private final BattleIdentityAccess identity;"));
        assertTrue(source.contains("private final BattleEffectChainAccess effectChain;"));
        assertFalse(source.contains("getSession()"),
            "聚合视图 getter SHALL 删除，调用方改用窄接口 getter");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：窄接口 getter 返回构造时注入的同一实例")
    void runtimeObjectNarrowed_narrowGettersReturnInjectedInstances() {
        BattlePlayerLookup playerLookup = mock(BattlePlayerLookup.class);
        BattleConfigLookup configLookup = mock(BattleConfigLookup.class);
        BattleIdentityAccess identity = mock(BattleIdentityAccess.class);
        BattleEffectChainAccess effectChain = mock(BattleEffectChainAccess.class);
        SightContext ctx = new SightContext(playerLookup, configLookup, identity, effectChain,
            () -> 1234L);

        assertSame(playerLookup, ctx.getPlayerLookup());
        assertSame(configLookup, ctx.getConfigLookup());
        assertSame(identity, ctx.getIdentity());
        assertEquals(1234L, ctx.getNowMillis());
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：玩家查询能力仍委托到注入的窄接口")
    void runtimeObjectNarrowed_playerLookupStillDelegates() {
        BattlePlayerLookup playerLookup = mock(BattlePlayerLookup.class);
        when(playerLookup.resolvePlayerGuidByHeroObjGuid(7L)).thenReturn(99L);
        when(playerLookup.isPlayerObserver(7L)).thenReturn(true);
        SightContext ctx = new SightContext(playerLookup, null, null, null, () -> 0L);

        assertEquals(Long.valueOf(99L), ctx.resolvePlayerGuidByHeroObjGuid(7L));
        assertTrue(ctx.isPlayerObserver(7L));
        assertSame(playerLookup, ctx.getPlayerLookup(), "对称断言：能力未退化为空实现");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：两个 sight object 改用窄接口 getter")
    void runtimeObjectNarrowed_sightObjectsUseNarrowGetters() throws IOException {
        String buff = read(MAIN + "sight/object/BuffSightObject.java");
        String range = read(MAIN + "sight/object/RangeSightObject.java");
        assertFalse(buff.contains("getSession()"), "BuffSightObject SHALL 改用 getIdentity()");
        assertTrue(buff.contains("ctx.getIdentity().getCurrentBattleTimeMillis()"));
        assertFalse(range.contains("getSession()"), "RangeSightObject SHALL 改用 getConfigLookup()");
        assertTrue(range.contains("ctx.getConfigLookup()"));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：SightSystem 创建 SightContext 按 4 个窄接口字段传参")
    void runtimeObjectNarrowed_sightSystemInjectsFourCapabilityViews() throws IOException {
        String source = read(MAIN + "battle/system/SightSystem.java");
        assertTrue(source.contains("playerView, configLookup, identity, effectChain,"),
            "SightSystem 创建 SightContext SHALL 按 4 个窄接口字段分别传参");
        assertFalse(source.contains("session, session, session, session"),
            "聚合契约的 4 次重复传参 SHALL 随构造参数拆分一并消除");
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
