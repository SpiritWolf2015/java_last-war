package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@ExtendWith(MockitoExtension.class)
@DisplayName("对齐 C++ DoCoolDown：普攻 CD 特殊算法")
class NormalAttackCooldownCxxTest {

    @Mock
    private GameUnit caster;

    @Test
    @DisplayName("普攻：短间隔连点应在上一条冷却基础上累加整周期")
    void testNormalAttackCooldownAccumulateWithinWindow() {
        SkillConfig cfg = new SkillConfig(1001, "普通攻击",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setReleaseDuration(100);
        cfg.setPrepareDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setInstant(true);
        cfg.setRequiresTarget(false);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);

        // 使用千分比攻速（对齐 C++ eEffectCate_AttackSpeed）。1000=基准。
        when(caster.getAttackSpeed()).thenReturn(1000);

        Skill skill = new Skill(cfg, caster, QuerySupport.access());

        long t1 = 10_000L;
        skill.updateCooldown(t1);
        assertEquals(1100L, skill.getRemainingCooldown(t1));

        // 短间隔（满足：prevCdEnd + scaledRelease + 150 > now）
        long t2 = 10_050L;
        skill.updateCooldown(t2);

        // 预期：cooldownEnd = (t1 + 1100) + 1100 => 12200；remain = 12200 - 10050 = 2150
        assertEquals(2150L, skill.getRemainingCooldown(t2));

        // 间隔较久：应从本次 beginTime 重新计算（cooldownEnd = begin + standCooldown）
        long t3 = 20_000L;
        skill.updateCooldown(t3);
        assertEquals(1100L, skill.getRemainingCooldown(t3));
    }
}
