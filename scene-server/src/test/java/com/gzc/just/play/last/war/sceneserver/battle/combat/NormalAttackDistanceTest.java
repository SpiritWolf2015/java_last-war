package com.gzc.just.play.last.war.sceneserver.battle.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 普攻距离判定：对齐 C++ GetFPData(eEffectCAte_AttackDist)
 * （SSAI_Soldier.cpp:139、SSBTreeCon_SkillInDist.cpp:13、SSGUParameterMgr.cpp:64）。
 *
 * <p>历史缺陷：Java 只用技能配置的 castRange，普攻技能的 castRange 远大于单位 AttackDist，
 * 于是英雄普攻能打到明显更远的目标。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("普攻距离：用单位 AttackDist，不用技能 castRange")
class NormalAttackDistanceTest {

    @Mock
    private GameUnit attacker;

    @Mock
    private GameUnit target;

    private Skill normalAttackSkill;

    private Skill singleTargetSkill;

    @BeforeEach
    void setUp() {
                normalAttackSkill = new Skill(castRangeConfig(701, SkillType.NORMAL_ATTACK, 5000f), attacker,
            QuerySupport.access());
                singleTargetSkill = new Skill(castRangeConfig(702, SkillType.SINGLE_TARGET, 5000f), attacker,
            QuerySupport.access());
        setPosition(attacker, 0, 0);
    }

    @Test
    @DisplayName("普攻超出单位 AttackDist 时 SHALL 判为够不着")
    void normalAttackOutOfAttackDistIsOutOfRange() {
        when(attacker.getAttackDist()).thenReturn(100);
        setPosition(target, 200, 0);

        assertTrue(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()).isTargetOutOfRange(normalAttackSkill,
                attacker,
            target),
            "普攻 SHALL 用单位 AttackDist 判定，而不是技能 castRange");
    }

    @Test
    @DisplayName("普攻在单位 AttackDist 内时 SHALL 判为够得着")
    void normalAttackInsideAttackDistIsInRange() {
        when(attacker.getAttackDist()).thenReturn(100);
        setPosition(target, 50, 0);

        assertFalse(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()).isTargetOutOfRange(normalAttackSkill,
            attacker, target));
    }

    @Test
    @DisplayName("非普攻技能 SHALL 仍按技能配置的释放距离判定")
    void nonNormalAttackStillUsesCastRange() {
        when(attacker.getAttackDist()).thenReturn(100);
        setPosition(target, 200, 0);

        assertFalse(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()).isTargetOutOfRange(singleTargetSkill,
            attacker, target),
            "非普攻 SHALL NOT 被单位 AttackDist 覆盖");
    }

    @Test
    @DisplayName("单位未配置 AttackDist 时 SHALL 回退到技能配置距离")
    void missingAttackDistFallsBackToCastRange() {
        when(attacker.getAttackDist()).thenReturn(0);
        setPosition(target, 200, 0);

        assertFalse(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()).isTargetOutOfRange(normalAttackSkill,
            attacker, target),
            "AttackDist 为 0 时 SHALL 回退，SHALL NOT 把普攻距离判成 0");
    }

    private static SkillConfig castRangeConfig(int skillId, SkillType type, float castRange) {
        SkillConfig cfg = new SkillConfig(skillId, "dist-skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(type);
        cfg.setCastRange(castRange);
        return cfg;
    }

    private static void setPosition(GameUnit unit, double x, double z) {
        when(unit.getPosX()).thenReturn((double) (x));
        when(unit.getPosY()).thenReturn((double) (0.0));
        when(unit.getPosZ()).thenReturn((double) (z));
    }
}
