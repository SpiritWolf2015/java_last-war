package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.action.AbsorbMonsterAction;
import com.gzc.just.play.last.war.sceneserver.battle.action.GasExplosionAction;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.AbsorbFpEntry;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * battle 特殊动作应用服务：负责吸怪、爆气等独立动作的 battle/session 定位与编排。
 */
public class BattleSpecialActionAppService implements InBattleService {

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();

    private final HeroService heroService = new HeroService();

    private final CampRelationService campRelationService = new CampRelationService();

    BattleCommandExecutor battleCommandExecutor;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleSpecialActionAppService() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattleSpecialActionAppService(BattleCommandExecutor battleCommandExecutor) {
        this.battleCommandExecutor = battleCommandExecutor;
    }

    public void absorbMonster(long userId, int removeSlot) {
        final int slot = Math.max(0, Math.min(removeSlot, 1));
        battleCommandExecutor.executeInBattle(userId, new AbsorbMonsterAction(this, userId, slot));
    }

    public void gasExplosion(long userId) {
        battleCommandExecutor.executeInBattle(userId, new GasExplosionAction(this, userId));
    }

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

    private Hero resolveHero(BattleSession session, long heroObjGuid) {
        if (session == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit heroUnit = session.getCapabilityBundle().getUnit(heroObjGuid);
        return heroUnit instanceof Hero hero ? hero : null;
    }

    public void runAbsorbMonster(BattleSession session, long userId, int slot) {
        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(session, heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        Long lockedTarget = session.getLockedTarget(userId);
        if (lockedTarget == null || lockedTarget <= 0) {
            return;
        }

        GameUnit targetUnit = session.getCapabilityBundle().getUnit(lockedTarget);
        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (!(targetUnit instanceof NPC npc) || npc.isDead() || npc.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(targetUnit, hero)) {
            return;
        }

        int absorbSkillId = session.getCapabilityBundle().getUnitConfig().getNpcAbsorbSkillId(npc.getNpcTypeId());
        if (absorbSkillId <= 0) {
            return;
        }

        int absorbCost = session.getCapabilityBundle().getUnitConfig().getNpcAbsorbCost(npc);
        if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
            return;
        }
        if (absorbCost > 0 && !gameUnitQueryService.getCombatAccess(hero).changePersonalCp(hero, -absorbCost)) {
            return;
        }

        // 对齐 C++ AskRemoveAbsorbSkill：覆盖旧槽前先回退旧吸附属性
        int oldMonsterTypeId = heroService.getAbsorbMonsterTypeId(hero, slot);
        if (oldMonsterTypeId > 0) {
            UnitConfig oldNpcCfg = session.getCapabilityBundle().getUnitConfig().getNpcConfigByTypeId(oldMonsterTypeId);
            applyAbsorbFpChanges(hero, oldNpcCfg != null ? oldNpcCfg.absorbFpEntries : null, false);
        }

        heroService.setAbsorbSlot(hero, slot, npc.getNpcTypeId(), absorbSkillId);

        // 对齐 C++ CSSHero::ChangeFPInAbsorb(pNPCCfg, TRUE)：吸附时加属性
        UnitConfig npcCfg = session.getCapabilityBundle().getUnitConfig().getNpcConfigByTypeId(npc.getNpcTypeId());
        applyAbsorbFpChanges(hero, npcCfg != null ? npcCfg.absorbFpEntries : null, true);

        session.getCapabilityBundle().unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
        if (absorbCost > 0) {
            session.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
        }
        session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
    }

    public void runGasExplosion(BattleSession session, long userId) {
        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(session, heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        if (gameUnitQueryService.isUnderControl(hero) || hero.isStunned() || hero.isSilenced()) {
            return;
        }
        if (!gameUnitQueryService.getBehaviorAccess(hero).tryEnterFuryRunState(hero)) {
            return;
        }
        session.getCapabilityBundle().notifyFuryStateChanged(heroObjGuid);
        session.notifyService().notifyFuryValueChanged(heroObjGuid);
        session.getCapabilityBundle().notifySkillInfoChanged(heroObjGuid);
        session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);

    }
}
