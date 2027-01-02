package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyPlan;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillMountAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;

/**
 * 英雄道具槽位与道具运行时副作用的状态仓储：以单位主键定位实体，集中承载槽位读写、
 * CP / 属性写入、被动技能挂载与自动使用等具名更新入口。
 *
 * <p>本类属战斗内 dao 层，只在 battle owner 线程访问；业务侧 SHALL 只持有主键，
 * 读取经本表的具名查询入口，SHALL NOT 直接写实体。
 */
@BattleScope
public class GoodsSlotTable implements InBattleDao {

    private final UnitTable unitTable;

    private final GameUnitWriteDao gameUnitWriteDao;

    @Inject
    public GoodsSlotTable(UnitTable unitTable, GameUnitWriteDao gameUnitWriteDao) {
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.unitTable = unitTable;
    }

    /** 主键是否对应本场战斗的英雄实体。 */
    public boolean contains(long heroId) {
        return hero(heroId) != null;
    }

    public boolean isDead(long heroId) {
        Hero hero = hero(heroId);
        return hero != null && hero.isDead();
    }

    public int getPersonalCp(long heroId) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : hero.getPersonalCp();
    }

    public int getTeamCp(long heroId) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : hero.getTeamCp();
    }

    public int getGoodsSlotSize(long heroId, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsSlotSize(hero);
    }

    public int getGoodsTypeIdAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsTypeIdAt(hero, pos);
    }

    public int getGoodsCountAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsCountAt(hero, pos);
    }

    public int getGoodsSkillIdAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsSkillIdAt(hero, pos);
    }

    public int getGoodsSpecialFlagAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsSpecialFlagAt(hero, pos);
    }

    public boolean hasGoodsAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero != null && heroServiceAccess.hasGoodsAt(hero, pos);
    }

    public boolean isGoodsInvalidButNotDestroyAt(long heroId, int pos, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero != null && heroServiceAccess.isGoodsInvalidButNotDestroyAt(hero, pos);
    }

    public long getGoodsPassiveUniqueId(long heroId, int passiveSkillId, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        return hero == null ? 0 : heroServiceAccess.getGoodsPassiveUniqueId(hero, passiveSkillId);
    }

    /** 按主键解析实体并委托配置表计算购买计划；返回值是纯数据对象。 */
    public GoodsBuyPlan buildBuyPlan(long heroId, int itemTypeId, UnitConfigManager cfgMgr) {
        Hero hero = hero(heroId);
        return hero == null || cfgMgr == null ? null : cfgMgr.buildGoodsBuyPlan(hero, itemTypeId);
    }

    /** 按主键归一化并写入道具槽，归一化规则由 HeroGoodsSlotService 承载。 */
    public void setGoodsSlot(long heroId, int pos, int goodsTypeId, int skillId, int count,
        boolean ifComposed, int specialFlag, HeroGoodsSlotAccess heroGoodsSlotAccess) {
        Hero hero = hero(heroId);
        if (hero != null) {
            heroGoodsSlotAccess.setGoodsSlot(hero, pos, goodsTypeId, skillId, count, ifComposed, specialFlag);
        }
    }

    public void clearGoodsSlot(long heroId, int pos,
        BattleUnitBehaviorAccess behaviorAccess) {
        Hero hero = hero(heroId);
        if (hero != null) {
            behaviorAccess.clearGoodsSlot(hero, pos);
        }
    }

    public void resetGoodsStateAt(long heroId, int pos,
        BattleUnitBehaviorAccess behaviorAccess) {
        Hero hero = hero(heroId);
        if (hero != null) {
            behaviorAccess.resetGoodsStateAt(hero, pos);
        }
    }

    public void setGoodsComposedAt(long heroId, int pos, boolean composed, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        if (hero != null) {
            heroServiceAccess.setGoodsComposedAt(hero, pos, composed);
        }
    }

    public void swapGoodsSlots(long heroId, int fromPos, int toPos,
        BattleUnitBehaviorAccess behaviorAccess) {
        Hero hero = hero(heroId);
        if (hero != null) {
            behaviorAccess.swapGoodsSlots(hero, fromPos, toPos);
        }
    }

    public boolean changePersonalCp(long heroId, int delta, BattleCombatAccess combatAccess) {
        Hero hero = hero(heroId);
        return hero != null && combatAccess.changePersonalCp(hero, delta);
    }

    public boolean changeTeamCp(long heroId, int delta, BattleCombatAccess combatAccess) {
        Hero hero = hero(heroId);
        return hero != null && combatAccess.changeTeamCp(hero, delta);
    }

    /** 按属性类别应用道具效果增量；分支形态对齐原 applyGoodsEffects。 */
    public void updateGoodsAttribute(long heroId, int attrType, int delta, BattleCombatAccess combatAccess) {
        Hero hero = hero(heroId);
        if (hero == null) {
            return;
        }
        if (attrType == 5) {
            unitTable.updatePhysicalAttack(heroId, hero.getPhysicalAttack() + delta);
        } else if (attrType == 6) {
            unitTable.updateMagicAttack(heroId, hero.getMagicAttack() + delta);
        } else if (attrType == 7) {
            unitTable.updatePhysicalDefense(heroId, hero.getPhysicalDefense() + delta);
        } else if (attrType == 8) {
            unitTable.updateMagicDefense(heroId, hero.getMagicDefense() + delta);
        } else if (attrType == 9) {
            combatAccess.addMoveSpeed(hero, delta);
        } else if (attrType == 10) {
            combatAccess.addAttackSpeed(hero, delta);
        } else if (attrType == 11) {
            combatAccess.modifyAttribute(hero, AttributeType.MAX_HEALTH, delta);
        } else if (attrType == 12) {
            combatAccess.modifyAttribute(hero, AttributeType.MAX_MANA, delta);
        } else if (attrType == 13) {
            combatAccess.modifyAttribute(hero,
                AttributeType.HEALTH_RECOVER_RATE, delta);
        } else if (attrType == 14) {
            combatAccess.modifyAttribute(hero,
                AttributeType.MANA_RECOVER_RATE, delta);
        } else if (attrType == 20) {
            gameUnitWriteDao.setLifeSteal(hero, (int) hero.getLifeSteal() + delta);
        } else if (attrType == 23) {
            gameUnitWriteDao.setCritRate(hero, hero.getCritRate() + delta);
        } else if (attrType == 24) {
            gameUnitWriteDao.setCritDamage(hero, hero.getCritDamage() + delta);
        } else if (attrType == 30) {
            gameUnitWriteDao.setArmorPenetration(hero, hero.getArmorPenetration() + delta);
        } else if (attrType == 31) {
            gameUnitWriteDao.setArmorPenetrationPercentPermille(hero,
                hero.getArmorPenetrationPercentPermille() + delta);
        } else if (attrType == 32) {
            gameUnitWriteDao.setMagicPenetration(hero, hero.getMagicPenetration() + delta);
        } else if (attrType == 33) {
            gameUnitWriteDao.setMagicPenetrationPercentPermille(hero,
                hero.getMagicPenetrationPercentPermille() + delta);
        } else if (attrType == 34) {
            gameUnitWriteDao.setCooldownReducePermille(hero, hero.getCooldownReducePermille() + delta);
        } else if (attrType == 35) {
            gameUnitWriteDao.setPhysicalDamageReduceRate(hero, hero.getPhysicalDamageReduceRate() + delta);
        } else if (attrType == 36) {
            gameUnitWriteDao.setMagicDamageReduceRate(hero, hero.getMagicDamageReduceRate() + delta);
        } else if (attrType == 37) {
            gameUnitWriteDao.setTrueDamageReduceRate(hero, hero.getTrueDamageReduceRate() + delta);
        } else if (attrType == 38) {
            gameUnitWriteDao.setPhysicalDamageReduceNum(hero, hero.getPhysicalDamageReduceNum() + delta);
        } else if (attrType == 39) {
            gameUnitWriteDao.setMagicDamageReduceNum(hero, hero.getMagicDamageReduceNum() + delta);
        } else if (attrType == 40) {
            gameUnitWriteDao.setTrueDamageReduceNum(hero, hero.getTrueDamageReduceNum() + delta);
        } else if (attrType == 41) {
            gameUnitWriteDao.setSpellVamp(hero, (int) hero.getSpellVamp() + delta);
        }
    }

    /** 挂载道具被动技能，能力域管理器由 service 传入，本表不持有其窄接口字段。 */
    public void mountPassiveSkills(long heroId, GoodsBuyConfig goodsCfg, PassiveSkillMountAccess manager,
        BattleUnitBehaviorAccess behaviorAccess, HeroServiceAccess heroServiceAccess) {
        Hero hero = hero(heroId);
        if (hero == null || manager == null || goodsCfg == null
            || goodsCfg.passiveSkillIds == null || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0
                || heroServiceAccess.getGoodsPassiveUniqueId(hero, passiveSkillId) > 0) {
                continue;
            }
            long uniqueId = manager.addPassiveSkill(hero, passiveSkillId, System.currentTimeMillis());
            if (uniqueId > 0) {
                behaviorAccess.bindGoodsPassiveUniqueId(hero, passiveSkillId,
                    uniqueId);
            }
        }
    }

    /** 卸载单个道具被动技能；是否仍有其它槽位持有由 service 侧判定后调用本入口。 */
    public void unmountPassiveSkill(long heroId, int passiveSkillId, PassiveSkillMountAccess manager,
        BattleUnitBehaviorAccess behaviorAccess) {
        Hero hero = hero(heroId);
        if (hero == null || manager == null || passiveSkillId <= 0) {
            return;
        }
        long uniqueId = behaviorAccess.unbindGoodsPassiveUniqueId(hero,
            passiveSkillId);
        if (uniqueId > 0) {
            manager.removePassiveSkill(uniqueId);
        }
    }

    /** 自动使用买到的道具技能；技能管理器由 service 传入。 */
    public boolean autoUseBoughtGoods(long heroId, int skillId, BattleUnitSpaceLookup unitSpace) {
        Hero hero = hero(heroId);
        if (hero == null || skillId <= 0 || unitSpace == null) {
            return false;
        }
        UnitSkillManagerAccess skillManager = unitSpace.getSkillManager(heroId);
        if (skillManager == null) {
            return false;
        }
        return skillManager.startCastSkill(skillId, hero,
            (float) hero.getPosX(), (float) hero.getPosY(), (float) hero.getPosZ(),
            System.currentTimeMillis());
    }

    private Hero hero(long heroId) {
        if (heroId <= 0) {
            return null;
        }
        GameUnit unit = unitTable.getUnit(heroId);
        return unit instanceof Hero hero ? hero : null;
    }
}
