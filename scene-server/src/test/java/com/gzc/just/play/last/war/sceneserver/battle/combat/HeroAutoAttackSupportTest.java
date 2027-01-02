package com.gzc.just.play.last.war.sceneserver.battle.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 普攻技能解析回归测试。
 *
 * <p>对齐 C++ CSSHero::LoadHeroCfg：普攻不是全局固定 ID，而是单位配置表 aun32SkillList 里
 * bIfNomalAttack 的那一条。历史实现硬编码 1001，而配置表里根本没有 1001 这条技能，
 * 导致普攻永远起不了手。
 */
@DisplayName("HeroAutoAttackService：普攻技能解析")
class HeroAutoAttackSupportTest {

    @Test
    @DisplayName("从单位技能槽里挑出 bIfNomalAttack 的技能")
    void pickNormalAttackSkillFromSlots() {
        SkillConfigManager cfgMgr = new SkillConfigManager(new CampRelationService(
            new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(), new SkillTypeService());
        HeroAutoAttackService service = new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO),
            new ProcessPositionQueryDao()),
            QuerySupport.unitQuery(),
            new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
            new CampRelationService(new ProcessGameObjectCampQueryDao()));
        cfgMgr.addSkillConfig(skill(1202101, "龙卷风", SkillType.SINGLE_TARGET, false));
        // 反例：skillType 恰好是 NORMAL_ATTACK，但 bIfNomalAttack=0
        // （C++ ESkillType 的 1 是 ESkillType_Plus，不能只看 skillType）
        cfgMgr.addSkillConfig(skill(1302101, "龙卷风EX", SkillType.NORMAL_ATTACK, false));
        cfgMgr.addSkillConfig(skill(1101101, "风暴女攻击", SkillType.NORMAL_ATTACK, true));

        int[] slots = {1202101, 1302101, 1101101, 0, 0, 0, 0};
        assertEquals(1101101, service.pickNormalAttackSkillId(slots, cfgMgr));
    }

    @Test
    @DisplayName("历史硬编码的 1001 不是普攻技能（配置表里不存在）")
    void legacyHardcodedIdIsNotNormalAttack() {
        SkillConfigManager cfgMgr = new SkillConfigManager(new CampRelationService(
            new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(), new SkillTypeService());
        HeroAutoAttackService service = new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO),
            new ProcessPositionQueryDao()),
            QuerySupport.unitQuery(),
            new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
            new CampRelationService(new ProcessGameObjectCampQueryDao()));
        assertEquals(0, service.pickNormalAttackSkillId(
            new int[]{BattleSystemConsts.NORMAL_ATTACK_SKILL_ID}, cfgMgr));
    }

    @Test
    @DisplayName("槽位为空 / 无普攻技能时返回 0")
    void returnsZeroWhenUnresolved() {
        SkillConfigManager cfgMgr = new SkillConfigManager(new CampRelationService(
            new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(), new SkillTypeService());
        HeroAutoAttackService service = new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
            new ProcessGameUnitQueryDao(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO),
            new ProcessPositionQueryDao()),
            QuerySupport.unitQuery(),
            new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
            new CampRelationService(new ProcessGameObjectCampQueryDao()));
        cfgMgr.addSkillConfig(skill(1202101, "龙卷风", SkillType.SINGLE_TARGET, false));
        assertEquals(0, service.pickNormalAttackSkillId(new int[]{1202101}, cfgMgr));
        assertEquals(0, service.pickNormalAttackSkillId(null, cfgMgr));
        assertEquals(0, service.pickNormalAttackSkillId(new int[]{0}, null));
    }

    private static SkillConfig skill(int id, String name, SkillType type, boolean normalAttack) {
        SkillConfig cfg = new SkillConfig(id, name, new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillType(type);
        cfg.setNormalAttack(normalAttack);
        return cfg;
    }
}
