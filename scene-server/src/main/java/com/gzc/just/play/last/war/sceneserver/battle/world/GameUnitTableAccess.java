package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * GameUnit 运行态具名更新的只读窄接口：由本场 GameUnitTableDao 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 dao 实现类型。
 */
public interface GameUnitTableAccess {

    UnitTable getUnitTable(GameUnit unit);

    void updateCurrentTargetObjGuid(GameUnit unit, long value);

    void updateAlive(GameUnit unit, boolean value);

    void updateArmorPenetration(GameUnit unit, int value);

    void updateArmorPenetrationPercentPermille(GameUnit unit, int value);

    void updateAttack(GameUnit unit, double value);

    void updateAttackDist(GameUnit unit, int value);

    void updateAttackSpeed(GameUnit unit, int value);

    void updateBlinded(GameUnit unit, boolean value);

    void updateCooldownReducePermille(GameUnit unit, int value);

    void updateCritDamage(GameUnit unit, int value);

    void updateCritRate(GameUnit unit, int value);

    void updateCriticalRate(GameUnit unit, double value);

    void updateCurrentAttackerObjGuid(GameUnit unit, long value);

    void updateCurrentEnemyObjGuid(GameUnit unit, long value);

    void updateCurrentHealth(GameUnit unit, int value);

    void updateCurrentMana(GameUnit unit, int value);

    void updateDamageReduceRate(GameUnit unit, int value);

    void updateDead(GameUnit unit, boolean value);

    void updateDeathCount(GameUnit unit, int value);

    void updateDeathTime(GameUnit unit, long value);

    void updateDefense(GameUnit unit, double value);

    void updateDisarmed(GameUnit unit, boolean value);

    void updateDodgeRate(GameUnit unit, int value);

    void updateHealthRecoverAccumulator(GameUnit unit, double value);

    void updateHealthRecoverDelay(GameUnit unit, long value);

    void updateHealthRecoverRate(GameUnit unit, double value);

    void updateHurtRecordPos(GameUnit unit, int value);

    void updateKillCount(GameUnit unit, int value);

    void updateLastDamageTakenTimeMillis(GameUnit unit, long value);

    void updateLastHealthRecoverTime(GameUnit unit, long value);

    void updateLastHpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value);

    void updateLastManaConsumeTimeMillis(GameUnit unit, long value);

    void updateLastManaRecoverTime(GameUnit unit, long value);

    void updateLastMpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value);

    void updateLifeSteal(GameUnit unit, float value);

    void updateLockedTargetObjGuid(GameUnit unit, long value);

    void updateMagicAttack(GameUnit unit, int value);

    void updateMagicDamageReduceNum(GameUnit unit, int value);

    void updateMagicDamageReduceRate(GameUnit unit, int value);

    void updateMagicDefense(GameUnit unit, int value);

    void updateMagicPenetration(GameUnit unit, int value);

    void updateMagicPenetrationPercentPermille(GameUnit unit, int value);

    void updateManaRecoverAccumulator(GameUnit unit, double value);

    void updateManaRecoverDelay(GameUnit unit, long value);

    void updateManaRecoverRate(GameUnit unit, double value);

    void updateMaxHealth(GameUnit unit, int value);

    void updateMaxMana(GameUnit unit, int value);

    void updatePersonalCp(GameUnit unit, int value);

    void updatePhysicalAttack(GameUnit unit, int value);

    void updatePhysicalDamageReduceNum(GameUnit unit, int value);

    void updatePhysicalDamageReduceRate(GameUnit unit, int value);

    void updatePhysicalDefense(GameUnit unit, int value);

    void updateReliveEndTimeMillis(GameUnit unit, long value);

    void updateReliving(GameUnit unit, boolean value);

    void updateRooted(GameUnit unit, boolean value);

    void updateShieldExpireTimeMillis(GameUnit unit, long value);

    void updateShieldValue(GameUnit unit, int value);

    void updateSilenced(GameUnit unit, boolean value);

    void updateSkillSyncState(GameUnit unit, SkillState value);

    void updateSpellVamp(GameUnit unit, float value);

    void updateStunned(GameUnit unit, boolean value);

    void updateTeamCp(GameUnit unit, int value);

    void updateTotalDamageReceived(GameUnit unit, int value);

    void updateTrueDamageReduceNum(GameUnit unit, int value);

    void updateTrueDamageReduceRate(GameUnit unit, int value);

}
