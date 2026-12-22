package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位以主键定位的状态更新入口（由 GameUnitUtils 按职责拆分，规则 4.1 四层架构）。
 */
@BattleScope
public class GameUnitTableDao implements InBattleDao {
    @Inject
    public GameUnitTableDao() {
    }

/** 读取本场单位表（dao 层变更入口）；standalone 单位返回 null。 */
    public static UnitTable getUnitTable(GameUnit unit) {
        if (unit == null || unit.getBattleSession() == null) {
            return null;
        }
        return unit.getBattleSession().getUnitTable();
    }
/** 具名更新 currentTargetObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentTargetObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentTargetObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentTargetObjGuid(value);
    }
/** 具名更新 alive：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAlive(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAlive(unit.getObjectId(), value);
            return;
        }
        unit.setAlive(value);
    }
/** 具名更新 armorPenetration：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateArmorPenetration(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateArmorPenetration(unit.getObjectId(), value);
            return;
        }
        unit.setArmorPenetration(value);
    }
/** 具名更新 armorPenetrationPercentPermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateArmorPenetrationPercentPermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateArmorPenetrationPercentPermille(unit.getObjectId(), value);
            return;
        }
        unit.setArmorPenetrationPercentPermille(value);
    }
/** 具名更新 attack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttack(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttack(unit.getObjectId(), value);
            return;
        }
        unit.setAttack(value);
    }
/** 具名更新 attackDist：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttackDist(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttackDist(unit.getObjectId(), value);
            return;
        }
        unit.setAttackDist(value);
    }
/** 具名更新 attackSpeed：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttackSpeed(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttackSpeed(unit.getObjectId(), value);
            return;
        }
        unit.setAttackSpeed(value);
    }
/** 具名更新 blinded：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateBlinded(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateBlinded(unit.getObjectId(), value);
            return;
        }
        unit.setBlinded(value);
    }
/** 具名更新 cooldownReducePermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCooldownReducePermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCooldownReducePermille(unit.getObjectId(), value);
            return;
        }
        unit.setCooldownReducePermille(value);
    }
/** 具名更新 critDamage：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCritDamage(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCritDamage(unit.getObjectId(), value);
            return;
        }
        unit.setCritDamage(value);
    }
/** 具名更新 critRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCritRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCritRate(unit.getObjectId(), value);
            return;
        }
        unit.setCritRate(value);
    }
/** 具名更新 criticalRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCriticalRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCriticalRate(unit.getObjectId(), value);
            return;
        }
        unit.setCriticalRate(value);
    }
/** 具名更新 currentAttackerObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentAttackerObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentAttackerObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentAttackerObjGuid(value);
    }
/** 具名更新 currentEnemyObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentEnemyObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentEnemyObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentEnemyObjGuid(value);
    }
/** 具名更新 currentHealth：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentHealth(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentHealth(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentHealth(value);
    }
/** 具名更新 currentMana：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentMana(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentMana(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentMana(value);
    }
/** 具名更新 damageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setDamageReduceRate(value);
    }
/** 具名更新 dead：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDead(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDead(unit.getObjectId(), value);
            return;
        }
        unit.setDead(value);
    }
/** 具名更新 deathCount：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDeathCount(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDeathCount(unit.getObjectId(), value);
            return;
        }
        unit.setDeathCount(value);
    }
/** 具名更新 deathTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDeathTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDeathTime(unit.getObjectId(), value);
            return;
        }
        unit.setDeathTime(value);
    }
/** 具名更新 defense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDefense(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDefense(unit.getObjectId(), value);
            return;
        }
        unit.setDefense(value);
    }
/** 具名更新 disarmed：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDisarmed(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDisarmed(unit.getObjectId(), value);
            return;
        }
        unit.setDisarmed(value);
    }
/** 具名更新 dodgeRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDodgeRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDodgeRate(unit.getObjectId(), value);
            return;
        }
        unit.setDodgeRate(value);
    }
/** 具名更新 healthRecoverAccumulator：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverAccumulator(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverAccumulator(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverAccumulator(value);
    }
/** 具名更新 healthRecoverDelay：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverDelay(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverDelay(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverDelay(value);
    }
/** 具名更新 healthRecoverRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverRate(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverRate(value);
    }
/** 具名更新 hurtRecordPos：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHurtRecordPos(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHurtRecordPos(unit.getObjectId(), value);
            return;
        }
        unit.setHurtRecordPos(value);
    }
/** 具名更新 killCount：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateKillCount(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateKillCount(unit.getObjectId(), value);
            return;
        }
        unit.setKillCount(value);
    }
/** 具名更新 lastDamageTakenTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastDamageTakenTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastDamageTakenTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setLastDamageTakenTimeMillis(value);
    }
/** 具名更新 lastHealthRecoverTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastHealthRecoverTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastHealthRecoverTime(unit.getObjectId(), value);
            return;
        }
        unit.setLastHealthRecoverTime(value);
    }
/** 具名更新 lastHpChangeReason：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastHpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastHpChangeReason(unit.getObjectId(), value);
            return;
        }
        unit.setLastHpChangeReason(value);
    }
/** 具名更新 lastManaConsumeTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastManaConsumeTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastManaConsumeTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setLastManaConsumeTimeMillis(value);
    }
/** 具名更新 lastManaRecoverTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastManaRecoverTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastManaRecoverTime(unit.getObjectId(), value);
            return;
        }
        unit.setLastManaRecoverTime(value);
    }
/** 具名更新 lastMpChangeReason：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastMpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastMpChangeReason(unit.getObjectId(), value);
            return;
        }
        unit.setLastMpChangeReason(value);
    }
/** 具名更新 lifeSteal：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLifeSteal(GameUnit unit, float value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLifeSteal(unit.getObjectId(), value);
            return;
        }
        unit.setLifeSteal(value);
    }
/** 具名更新 lockedTargetObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLockedTargetObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLockedTargetObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setLockedTargetObjGuid(value);
    }
/** 具名更新 magicAttack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicAttack(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicAttack(unit.getObjectId(), value);
            return;
        }
        unit.setMagicAttack(value);
    }
/** 具名更新 magicDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDamageReduceNum(value);
    }
/** 具名更新 magicDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDamageReduceRate(value);
    }
/** 具名更新 magicDefense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDefense(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDefense(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDefense(value);
    }
/** 具名更新 magicPenetration：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicPenetration(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicPenetration(unit.getObjectId(), value);
            return;
        }
        unit.setMagicPenetration(value);
    }
/** 具名更新 magicPenetrationPercentPermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicPenetrationPercentPermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicPenetrationPercentPermille(unit.getObjectId(), value);
            return;
        }
        unit.setMagicPenetrationPercentPermille(value);
    }
/** 具名更新 manaRecoverAccumulator：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverAccumulator(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverAccumulator(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverAccumulator(value);
    }
/** 具名更新 manaRecoverDelay：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverDelay(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverDelay(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverDelay(value);
    }
/** 具名更新 manaRecoverRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverRate(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverRate(value);
    }
/** 具名更新 maxHealth：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMaxHealth(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMaxHealth(unit.getObjectId(), value);
            return;
        }
        unit.setMaxHealth(value);
    }
/** 具名更新 maxMana：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMaxMana(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMaxMana(unit.getObjectId(), value);
            return;
        }
        unit.setMaxMana(value);
    }
/** 具名更新 personalCp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePersonalCp(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePersonalCp(unit.getObjectId(), value);
            return;
        }
        unit.setPersonalCp(value);
    }
/** 具名更新 physicalAttack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalAttack(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalAttack(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalAttack(value);
    }
/** 具名更新 physicalDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDamageReduceNum(value);
    }
/** 具名更新 physicalDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDamageReduceRate(value);
    }
/** 具名更新 physicalDefense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDefense(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDefense(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDefense(value);
    }
/** 具名更新 reliveEndTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateReliveEndTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateReliveEndTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setReliveEndTimeMillis(value);
    }
/** 具名更新 reliving：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateReliving(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateReliving(unit.getObjectId(), value);
            return;
        }
        unit.setReliving(value);
    }
/** 具名更新 rooted：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateRooted(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateRooted(unit.getObjectId(), value);
            return;
        }
        unit.setRooted(value);
    }
/** 具名更新 shieldExpireTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateShieldExpireTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateShieldExpireTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setShieldExpireTimeMillis(value);
    }
/** 具名更新 shieldValue：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateShieldValue(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateShieldValue(unit.getObjectId(), value);
            return;
        }
        unit.setShieldValue(value);
    }
/** 具名更新 silenced：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSilenced(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSilenced(unit.getObjectId(), value);
            return;
        }
        unit.setSilenced(value);
    }
/** 具名更新 skillSyncState：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSkillSyncState(GameUnit unit, SkillState value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSkillSyncState(unit.getObjectId(), value);
            return;
        }
        unit.setSkillSyncState(value);
    }
/** 具名更新 spellVamp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSpellVamp(GameUnit unit, float value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSpellVamp(unit.getObjectId(), value);
            return;
        }
        unit.setSpellVamp(value);
    }
/** 具名更新 stunned：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateStunned(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateStunned(unit.getObjectId(), value);
            return;
        }
        unit.setStunned(value);
    }
/** 具名更新 teamCp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTeamCp(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTeamCp(unit.getObjectId(), value);
            return;
        }
        unit.setTeamCp(value);
    }
/** 具名更新 totalDamageReceived：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTotalDamageReceived(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTotalDamageReceived(unit.getObjectId(), value);
            return;
        }
        unit.setTotalDamageReceived(value);
    }
/** 具名更新 trueDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTrueDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTrueDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setTrueDamageReduceNum(value);
    }
/** 具名更新 trueDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTrueDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTrueDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setTrueDamageReduceRate(value);
    }
}
