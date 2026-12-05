package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleHurtRuleService 收口 guide/受击规则运行态")
class BattleHurtRuleServiceTest {

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession session;

    private BattleHurtRuleService service;

    @BeforeEach
    void setUp() {
        service = new BattleHurtRuleService(TestBundles.from(new TestCapabilitySource(session)));
    }

    @Test
    @DisplayName("应惰性初始化 guide 规则并处理英雄无敌与死亡清理")
    void shouldLazyInitGuideRuleAndHandleHeroInvincibleLifecycle() {
        assertNull(service.getGuideBattleEventRuleIfPresent());

        GuideBattleEventRule first = service.enableGuideBattleEventRule();
        GuideBattleEventRule second = service.enableGuideBattleEventRule();

        assertNotNull(first);
        assertSame(first, second);
        assertSame(first, service.getGuideBattleEventRuleIfPresent());

        GameUnit defender = mock(GameUnit.class);
        when(defender.getObjectId()).thenReturn(1001L);
        when(defender.isDead()).thenReturn(false);
        when(defender.getObjectType()).thenReturn(GameObjectType.HERO);

        GameUnit attacker = mock(GameUnit.class);

        service.setGuideHeroInvincible(1001L, true);
        assertFalse(service.checkObjCanBeHurt(defender, attacker), "英雄无敌开启后应拒绝受击");

        service.onGuideHeroDead(1001L);
        assertTrue(service.checkObjCanBeHurt(defender, attacker), "英雄死亡后应清理无敌态");
    }

    @Test
    @DisplayName("应通过服务放开指定建筑受击")
    void shouldAllowGuideBuildingBeHurtViaService() {
        GameUnit building = mock(GameUnit.class);
        when(building.getObjectId()).thenReturn(90001L);
        when(building.isDead()).thenReturn(false);
        when(building.getObjectType()).thenReturn(GameObjectType.BUILDING);

        GameUnit attacker = mock(GameUnit.class);
        when(attacker.getObjectType()).thenReturn(GameObjectType.HERO);

        service.enableGuideBattleEventRule();
        assertFalse(service.checkObjCanBeHurt(building, attacker), "默认不应允许建筑受击");

        service.allowGuideBuildingBeHurt(90001L);
        assertTrue(service.checkObjCanBeHurt(building, attacker), "放开后应允许指定建筑受击");
    }

    @Test
    @DisplayName("checker 异常时应兜底放行")
    void checkerExceptionShouldFallbackToAllow() {
        when(session.getCapabilityBundle().getBattleId()).thenReturn(42L);
        service.setObjCanBeHurtChecker((beHurtObj, atkObj) -> {
            throw new IllegalStateException("boom");
        });

        assertTrue(service.checkObjCanBeHurt(mock(GameUnit.class), mock(GameUnit.class)));
    }

}
