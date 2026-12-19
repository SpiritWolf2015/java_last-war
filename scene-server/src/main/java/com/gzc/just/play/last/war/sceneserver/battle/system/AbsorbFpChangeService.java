package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.AbsorbFpEntry;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 吸怪属性变更规则服务：遍历吸附配置条目做属性加减，不持有战斗运行态。
 */
@BattleScope
public class AbsorbFpChangeService implements InBattleService {
    @Inject
        public AbsorbFpChangeService(GameUnitWriteDao gameUnitWriteDao,
        GameUnitQueryService gameUnitQueryService, GameUnitTableDao gameUnitTableDao) {
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitTableDao = gameUnitTableDao;
    }

    private final GameUnitWriteDao gameUnitWriteDao;

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitTableDao gameUnitTableDao;

    /**
     * 对齐 C++ CSSHero::ChangeFPInAbsorb(pNPCCfg, bAdd)：
     * 遍历 n32AbsorbAttriChange[] + n32ConsumePer[]，对每个非零条目做属性加减。
     * <p>
     * C++ 语义：n32ChangeNum 做固定值加减，n32Persent 做百分比千分比加减。
     * Java 当前无 FP 管理器，采用与 goods effect 相同的直接属性修改模式。
     */
    public void applyAbsorbFpChanges(Hero hero, List<AbsorbFpEntry> entries, boolean add) {
        if (hero == null || entries == null || entries.isEmpty()) {
            return;
        }
        for (AbsorbFpEntry entry : entries) {
            int ec = entry.effectCate;
            int delta = add ? entry.changeNum : -entry.changeNum;
            int percentDelta = add ? entry.percent : -entry.percent;
            var switchKey = ec;
            if (switchKey == 5) {
                gameUnitTableDao.updatePhysicalAttack(hero, hero.getPhysicalAttack() + delta);
            } else if (switchKey == 6) {
                gameUnitTableDao.updateMagicAttack(hero, hero.getMagicAttack() + delta);
            } else if (switchKey == 7) {
                gameUnitTableDao.updatePhysicalDefense(hero, hero.getPhysicalDefense() + delta);
            } else if (switchKey == 8) {
                gameUnitTableDao.updateMagicDefense(hero, hero.getMagicDefense() + delta);
            } else if (switchKey == 9) {
                gameUnitQueryService.getCombatAccess(hero).addMoveSpeed(hero, delta);
            } else if (switchKey == 10) {
                gameUnitQueryService.getCombatAccess(hero).addAttackSpeed(hero, delta);
            } else if (switchKey == 11) {
                gameUnitQueryService.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_HEALTH, delta);
            } else if (switchKey == 12) {
                gameUnitQueryService.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_MANA, delta);
            } else if (switchKey == 13) {
                gameUnitQueryService.getCombatAccess(hero).modifyAttribute(hero,
                AttributeType.HEALTH_RECOVER_RATE, delta);
            } else if (switchKey == 14) {
                gameUnitQueryService.getCombatAccess(hero).modifyAttribute(hero,
                AttributeType.MANA_RECOVER_RATE, delta);
            } else if (switchKey == 20) {
                gameUnitWriteDao.setLifeSteal(hero,
                gameUnitQueryService.getLifeStealPermilleInt(hero) + percentDelta);
            } else if (switchKey == 23) {
                gameUnitWriteDao.setCritRate(hero, hero.getCritRate() + percentDelta);
            } else if (switchKey == 24) {
                gameUnitWriteDao.setCritDamage(hero, hero.getCritDamage() + percentDelta);
            } else if (switchKey == 30) {
                gameUnitWriteDao.setArmorPenetration(hero, hero.getArmorPenetration() + delta);
            } else if (switchKey == 31) {
                gameUnitWriteDao.setArmorPenetrationPercentPermille(hero,
                hero.getArmorPenetrationPercentPermille() + percentDelta);
            } else if (switchKey == 32) {
                gameUnitWriteDao.setMagicPenetration(hero, hero.getMagicPenetration() + delta);
            } else if (switchKey == 33) {
                gameUnitWriteDao.setMagicPenetrationPercentPermille(hero,
                hero.getMagicPenetrationPercentPermille() + percentDelta);
            } else if (switchKey == 34) {
                gameUnitWriteDao.setCooldownReducePermille(hero,
                hero.getCooldownReducePermille() + percentDelta);
            } else if (switchKey == 35) {
                gameUnitWriteDao.setPhysicalDamageReduceRate(hero,
                hero.getPhysicalDamageReduceRate() + percentDelta);
            } else if (switchKey == 36) {
                gameUnitWriteDao.setMagicDamageReduceRate(hero,
                hero.getMagicDamageReduceRate() + percentDelta);
            } else if (switchKey == 37) {
                gameUnitWriteDao.setTrueDamageReduceRate(hero, hero.getTrueDamageReduceRate() + percentDelta);
            } else if (switchKey == 38) {
                gameUnitWriteDao.setPhysicalDamageReduceNum(hero, hero.getPhysicalDamageReduceNum() + delta);
            } else if (switchKey == 39) {
                gameUnitWriteDao.setMagicDamageReduceNum(hero, hero.getMagicDamageReduceNum() + delta);
            } else if (switchKey == 40) {
                gameUnitWriteDao.setTrueDamageReduceNum(hero, hero.getTrueDamageReduceNum() + delta);
            } else if (switchKey == 41) {
                gameUnitWriteDao.setSpellVamp(hero,
                gameUnitQueryService.getSpellVampPermilleInt(hero) + percentDelta);
            }
        }
    }
}
