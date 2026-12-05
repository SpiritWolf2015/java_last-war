package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;

/**
 * BattleSpawnSystem 构造依赖的回归守卫：构造 SHALL NOT 回调战斗上下文取 registry 句柄。
 */
@DisplayName("BattleSpawnSystem 构造依赖：不回调战斗上下文取 registry 句柄")
class BattleSpawnSystemDependencyTest {

    @Test
    @DisplayName("构造 SHALL NOT 调用战斗上下文的 registry getter")
    void constructionShouldNotFetchRegistryHandlesFromContext() {
        BattleSession session = mock(BattleSession.class);
        BattlePlayerLookup playerLookup = mock(BattlePlayerLookup.class);
        BattleUnitLookup unitLookup = mock(BattleUnitLookup.class);
        new BattleSpawnSystem(TestBundles.from(new TestCapabilitySource(session)),
            TestBundles.from(new TestCapabilitySource(session)),
            TestBundles.from(new TestCapabilitySource(session)), TestBundles.from(new TestCapabilitySource(session)),
                TestBundles.from(new TestCapabilitySource(session)),
                    TestBundles.from(new TestCapabilitySource(session)),
            playerLookup, unitLookup, SceneFunctionSwitchManager.allEnabled());
        verify(session, never()).getPlayerRegistry();
        verify(session, never()).getUnitRegistry();
    }
}
