package com.gzc.just.play.last.war.sceneserver.battle.action;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.space.CampRelationUtils;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.config.AbsorbFpEntry;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * battle 特殊动作应用服务：负责吸怪、爆气等独立动作的 battle/session 定位与编排。
 */
public class BattleSpecialActionAppUtils implements InBattleService {

    BattleCommandExecutor battleCommandExecutor;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleSpecialActionAppUtils() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattleSpecialActionAppUtils(BattleCommandExecutor battleCommandExecutor) {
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
    public static void applyAbsorbFpChanges(Hero hero, List<AbsorbFpEntry> entries, boolean add) {
        if (hero == null || entries == null || entries.isEmpty()) {
            return;
        }
        for (AbsorbFpEntry entry : entries) {
            int ec = entry.effectCate;
            int delta = add ? entry.changeNum : -entry.changeNum;
            int percentDelta = add ? entry.percent : -entry.percent;
            switch (ec) {
                case 5 -> hero.setPhysicalAttack(hero.getPhysicalAttack() + delta);
                case 6 -> hero.setMagicAttack(hero.getMagicAttack() + delta);
                case 7 -> hero.setPhysicalDefense(hero.getPhysicalDefense() + delta);
                case 8 -> hero.setMagicDefense(hero.getMagicDefense() + delta);
                case 9 -> GameUnitUtils.getCombatAccess(hero).addMoveSpeed(hero, delta);
                case 10 -> GameUnitUtils.getCombatAccess(hero).addAttackSpeed(hero, delta);
                case 11 -> GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_HEALTH, delta);
                case 12 -> GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_MANA, delta);
                case 13 ->
                    GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero,
                        AttributeType.HEALTH_RECOVER_RATE, delta);
                case 14 ->
                    GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero,
                        AttributeType.MANA_RECOVER_RATE, delta);
                case 20 ->
                    GameUnitUtils.setLifeSteal(hero,
                        GameUnitUtils.getLifeStealPermilleInt(hero) + percentDelta);
                case 23 -> GameUnitUtils.setCritRate(hero, hero.getCritRate() + percentDelta);
                case 24 -> GameUnitUtils.setCritDamage(hero, hero.getCritDamage() + percentDelta);
                case 30 -> GameUnitUtils.setArmorPenetration(hero, hero.getArmorPenetration() + delta);
                case 31 ->
                    GameUnitUtils.setArmorPenetrationPercentPermille(hero,
                        hero.getArmorPenetrationPercentPermille() + percentDelta);
                case 32 -> GameUnitUtils.setMagicPenetration(hero, hero.getMagicPenetration() + delta);
                case 33 ->
                    GameUnitUtils.setMagicPenetrationPercentPermille(hero,
                        hero.getMagicPenetrationPercentPermille() + percentDelta);
                case 34 -> GameUnitUtils.setCooldownReducePermille(hero,
                    hero.getCooldownReducePermille() + percentDelta);
                case 35 -> GameUnitUtils.setPhysicalDamageReduceRate(hero,
                    hero.getPhysicalDamageReduceRate() + percentDelta);
                case 36 -> GameUnitUtils.setMagicDamageReduceRate(hero,
                    hero.getMagicDamageReduceRate() + percentDelta);
                case 37 -> GameUnitUtils.setTrueDamageReduceRate(hero, hero.getTrueDamageReduceRate() + percentDelta);
                case 38 -> GameUnitUtils.setPhysicalDamageReduceNum(hero, hero.getPhysicalDamageReduceNum() + delta);
                case 39 -> GameUnitUtils.setMagicDamageReduceNum(hero, hero.getMagicDamageReduceNum() + delta);
                case 40 -> GameUnitUtils.setTrueDamageReduceNum(hero, hero.getTrueDamageReduceNum() + delta);
                case 41 ->
                    GameUnitUtils.setSpellVamp(hero,
                        GameUnitUtils.getSpellVampPermilleInt(hero) + percentDelta);
                default -> {
                }
            }
        }
    }

    private Hero resolveHero(BattleSession session, long heroObjGuid) {
        if (session == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit heroUnit = session.getUnit(heroObjGuid);
        return heroUnit instanceof Hero hero ? hero : null;
    }

    void runAbsorbMonster(BattleSession session, long userId, int slot) {
        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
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

        GameUnit targetUnit = session.getUnit(lockedTarget);
        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (!(targetUnit instanceof NPC npc) || npc.isDead() || npc.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!CampRelationUtils.isEnemy(targetUnit, hero)) {
            return;
        }

        int absorbSkillId = session.getUnitConfig().getNpcAbsorbSkillId(npc.getNpcTypeId());
        if (absorbSkillId <= 0) {
            return;
        }

        int absorbCost = session.getUnitConfig().getNpcAbsorbCost(npc);
        if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
            return;
        }
        if (absorbCost > 0 && !GameUnitUtils.getCombatAccess(hero).changePersonalCp(hero, -absorbCost)) {
            return;
        }

        // 对齐 C++ AskRemoveAbsorbSkill：覆盖旧槽前先回退旧吸附属性
        int oldMonsterTypeId = HeroUtils.getAbsorbMonsterTypeId(hero, slot);
        if (oldMonsterTypeId > 0) {
            UnitConfig oldNpcCfg = session.getUnitConfig().getNpcConfigByTypeId(oldMonsterTypeId);
            applyAbsorbFpChanges(hero, oldNpcCfg != null ? oldNpcCfg.absorbFpEntries : null, false);
        }

        HeroUtils.setAbsorbSlot(hero, slot, npc.getNpcTypeId(), absorbSkillId);

        // 对齐 C++ CSSHero::ChangeFPInAbsorb(pNPCCfg, TRUE)：吸附时加属性
        UnitConfig npcCfg = session.getUnitConfig().getNpcConfigByTypeId(npc.getNpcTypeId());
        applyAbsorbFpChanges(hero, npcCfg != null ? npcCfg.absorbFpEntries : null, true);

        session.unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
        if (absorbCost > 0) {
            session.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
        }
        session.notifyHeroInfoChanged(heroObjGuid);
    }

    void runGasExplosion(BattleSession session, long userId) {
        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(session, heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        if (GameUnitUtils.isUnderControl(hero) || hero.isStunned() || hero.isSilenced()) {
            return;
        }
        if (!GameUnitUtils.getBehaviorAccess(hero).tryEnterFuryRunState(hero)) {
            return;
        }
        session.notifyFuryStateChanged(heroObjGuid);
        session.notifyFuryValueChanged(heroObjGuid);
        session.notifySkillInfoChanged(heroObjGuid);
        session.notifyHeroInfoChanged(heroObjGuid);

    }
}
