package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroStandAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("英雄 AI 组件回归（对齐 C++ CSSAI_Hero）")
class HeroAiControllerTest {

    private HeroAiController newController() {
        Hero hero = new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        return hero.getHeroAi();
    }

    @Test
    @DisplayName("自动普攻运行态应挂在英雄 AI 上，进入即重建、清除即置空")
    void shouldManageAutoAttackRuntimeOnHeroAi() {
        HeroAiController ai = newController();
        long targetGuid = 2001L;

        assertNull(ai.getAutoAttack(), "初始不应处于自动普攻流程");

        ai.setAutoAttack(targetGuid, 4234L);
        HeroAutoAttackRuntime autoAttack = ai.getAutoAttack();
        assertNotNull(autoAttack);
        assertEquals(targetGuid, autoAttack.getTargetObjGuid());
        assertEquals(4234L, autoAttack.getStartedAtMillis());
        assertEquals(HeroAutoAttackRuntime.AttackState.PURSUE, autoAttack.getAttackState());

        ai.clearAutoAttack();
        assertNull(ai.getAutoAttack());
    }

    @Test
    @DisplayName("目标非正时应退出自动普攻（对齐 C++ AskStartAutoAttack 的入参校验）")
    void shouldClearAutoAttackWhenTargetInvalid() {
        HeroAiController ai = newController();

        ai.setAutoAttack(2001L, 1000L);
        assertNotNull(ai.getAutoAttack());

        ai.setAutoAttack(0L, 2000L);
        assertNull(ai.getAutoAttack(), "目标 objguid 非正时应退出自动普攻");
    }

    @Test
    @DisplayName("站立普攻尾窗应挂在英雄 AI 上，重复进入只刷新时间戳")
    void shouldManageStandAttackRuntimeOnHeroAi() {
        HeroAiController ai = newController();

        assertNull(ai.getStandAttack(), "初始不应处于站立普攻尾窗");

        ai.setStandAttack(5234L);
        HeroStandAttackRuntime standAttack = ai.getStandAttack();
        assertNotNull(standAttack);
        assertEquals(5234L, standAttack.getStartedAtMillis());

        ai.setStandAttack(6234L);
        assertSame(standAttack, ai.getStandAttack(), "尾窗内重复进入应保持同一运行态实例");
        assertEquals(6234L, standAttack.getStartedAtMillis(), "重复进入站立普攻尾态时应刷新时间戳");

        ai.clearStandAttack();
        assertNull(ai.getStandAttack());
    }
}
