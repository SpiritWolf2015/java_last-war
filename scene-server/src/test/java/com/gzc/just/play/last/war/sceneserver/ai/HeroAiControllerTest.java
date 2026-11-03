package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("英雄 AI 组件回归（对齐 C++ CSSAI_Hero）")
class HeroAiControllerTest {

    private HeroAiController newController() {
        Hero hero = new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        return hero.getHeroAi();
    }

    @Test
    @DisplayName("自动普攻：进入后应处于自动普攻且回到追击态")
    void shouldEnterAutoAttackAndResetToPursue() {
        HeroAiController ai = newController();
        long targetGuid = 2001L;

        assertFalse(ai.isAutoAttacking(), "初始不应处于自动普攻");

        ai.startAutoAttack(targetGuid, 4234L);
        assertTrue(ai.isAutoAttacking());
        assertEquals(targetGuid, ai.getAutoAttackTargetObjGuid());
        assertEquals(4234L, ai.getAutoAttackStartedAtMillis());
        assertEquals(HeroAiController.AttackState.PURSUE, ai.getAttackState());
    }

    @Test
    @DisplayName("自动普攻：目标非正时应退出")
    void shouldStopAutoAttackWhenTargetInvalid() {
        HeroAiController ai = newController();

        ai.startAutoAttack(2001L, 1000L);
        assertTrue(ai.isAutoAttacking());

        ai.startAutoAttack(0L, 2000L);
        assertFalse(ai.isAutoAttacking(), "目标 objguid 非正时应退出自动普攻");
        assertEquals(0L, ai.getAutoAttackTargetObjGuid());
    }

    @Test
    @DisplayName("自动普攻：起手态与追击移动时间戳应随 AI 组件推进")
    void shouldTrackAutoAttackPursueState() {
        HeroAiController ai = newController();

        ai.startAutoAttack(2001L, 1000L);
        ai.enterPursue(12.5, 34.5);
        assertEquals(HeroAiController.AttackState.PURSUE, ai.getAttackState());
        assertEquals(12.5, ai.getAutoAttackTargetX());
        assertEquals(34.5, ai.getAutoAttackTargetZ());

        ai.markAutoAttackMoveIssued(18.5, 40.5, 1500L);
        assertEquals(18.5, ai.getAutoAttackTargetX());
        assertEquals(40.5, ai.getAutoAttackTargetZ());
        assertEquals(1500L, ai.getAutoAttackMoveIssueMillis());

        ai.enterUseSkill();
        assertEquals(HeroAiController.AttackState.USE_SKILL, ai.getAttackState());

        ai.retargetAutoAttack(3001L, 2000L);
        assertEquals(3001L, ai.getAutoAttackTargetObjGuid());
        assertEquals(HeroAiController.AttackState.PURSUE, ai.getAttackState());
    }

    @Test
    @DisplayName("追击施法：进入后应随 AI 组件推进目标点")
    void shouldManageSkillChaseOnHeroAi() {
        HeroAiController ai = newController();
        long targetGuid = 2001L;

        assertFalse(ai.isChasingSkill(), "初始不应有待追击施放的技能");

        ai.startSkillChase(7001, targetGuid, 12.5, 34.5, 1234L);
        assertTrue(ai.isChasingSkill());
        assertEquals(7001, ai.getChaseSkillId());
        assertEquals(targetGuid, ai.getChaseTargetObjGuid());
        assertEquals(12.5, ai.getChaseTargetX());
        assertEquals(34.5, ai.getChaseTargetZ());
        assertEquals(1234L, ai.getChaseMoveIssueMillis());

        ai.refreshSkillChaseMoveTarget(18.5, 40.5, 2234L);
        assertEquals(18.5, ai.getChaseTargetX());
        assertEquals(40.5, ai.getChaseTargetZ());
        assertEquals(2234L, ai.getChaseMoveIssueMillis());

        ai.stopSkillChase();
        assertFalse(ai.isChasingSkill());
    }

    @Test
    @DisplayName("追击施法：技能或目标非法时不建立追击态")
    void shouldNotStartSkillChaseWhenInvalid() {
        HeroAiController ai = newController();

        ai.startSkillChase(0, 2001L, 1.0, 2.0, 1000L);
        assertFalse(ai.isChasingSkill(), "技能 ID 非正时不应建立追击态");

        ai.startSkillChase(7001, 0L, 1.0, 2.0, 1000L);
        assertFalse(ai.isChasingSkill(), "目标 objguid 非正时不应建立追击态");
    }

    @Test
    @DisplayName("站立普攻尾窗：重复进入只刷新时间戳")
    void shouldManageStandAttackOnHeroAi() {
        HeroAiController ai = newController();

        assertFalse(ai.isStandAttacking(), "初始不应处于站立普攻尾窗");

        ai.enterStandAttack(5234L);
        assertTrue(ai.isStandAttacking());
        assertEquals(5234L, ai.getStandAttackStartedAtMillis());

        ai.enterStandAttack(6234L);
        assertEquals(6234L, ai.getStandAttackStartedAtMillis(), "重复进入站立普攻尾态时应刷新时间戳");

        ai.stopStandAttack();
        assertFalse(ai.isStandAttacking());
    }
}
