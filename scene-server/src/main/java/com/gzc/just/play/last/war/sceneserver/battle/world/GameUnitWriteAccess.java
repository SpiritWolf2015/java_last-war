package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * GameUnit 运行态具名写入的只读窄接口：由本场 GameUnitWriteDao 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 dao 实现类型。
 */
public interface GameUnitWriteAccess {

    void setPersonalCp(GameUnit unit, int personalCp);

    void setTeamCp(GameUnit unit, int teamCp);

    void setHealthRecoverDelay(GameUnit unit, long healthRecoverDelay);

    void setManaRecoverDelay(GameUnit unit, long manaRecoverDelay);

    void setAttackDist(GameUnit unit, int attackDist);

    void setCurrentAttackerObjGuid(GameUnit unit, long currentAttackerObjGuid);

    void setCurrentEnemyObjGuid(GameUnit unit, long currentEnemyObjGuid);

    void setCooldownReducePermille(GameUnit unit, int cooldownReducePermille);

    void setCritDamage(GameUnit unit, int critDamage);

    void setArmorPenetration(GameUnit unit, int armorPenetration);

    void setMagicPenetration(GameUnit unit, int magicPenetration);

    void setArmorPenetrationPercentPermille(GameUnit unit, int armorPenetrationPercentPermille);

    void setMagicPenetrationPercentPermille(GameUnit unit, int magicPenetrationPercentPermille);

    void setDamageReduceRate(GameUnit unit, int damageReduceRate);

    void setPhysicalDamageReduceNum(GameUnit unit, int physicalDamageReduceNum);

    void setPhysicalDamageReduceRate(GameUnit unit, int physicalDamageReduceRate);

    void setMagicDamageReduceNum(GameUnit unit, int magicDamageReduceNum);

    void setMagicDamageReduceRate(GameUnit unit, int magicDamageReduceRate);

    void setTrueDamageReduceNum(GameUnit unit, int trueDamageReduceNum);

    void setTrueDamageReduceRate(GameUnit unit, int trueDamageReduceRate);

    void setSightInvisibleCounter(GameUnit unit, int sightInvisibleCounter);

    void setSightRevealCounter(GameUnit unit, int sightRevealCounter);

    void setSpeed(GameUnit unit, double speed);

    void setMoving(GameUnit unit, boolean moving);

    void setMoveSpeed(GameUnit unit, double moveSpeed);

    void setMoveMode(GameUnit unit, MoveMode moveMode);

    void setHasMoveTarget(GameUnit unit, boolean hasMoveTarget);

    void setForceMoveEndTimeMillis(GameUnit unit, long forceMoveEndTimeMillis);

    void setForceMoveSpeed(GameUnit unit, double forceMoveSpeed);

    void setForceMoveImpact(GameUnit unit, boolean forceMoveImpact);

    void setMovePath(GameUnit unit, java.util.List<WorldPoint> movePath);

    void setMovePathIndex(GameUnit unit, int movePathIndex);

    void setForceMoveEffectId(GameUnit unit, int forceMoveEffectId);

    void setForceMoveAppliedControl(GameUnit unit, boolean forceMoveAppliedControl);

    void setLastPathFailStartTimeMillis(GameUnit unit, long lastPathFailStartTimeMillis);

    void setNavMap(GameUnit unit, GridNavMap navMap);

    void setCriticalRate(GameUnit unit, double criticalRate);

    void setCritRate(GameUnit unit, int critRate);

    void setStunned(GameUnit unit, boolean stunned, long endTime);

    void setSilenced(GameUnit unit, boolean silenced, long endTime);

    void setRooted(GameUnit unit, boolean rooted, long endTime);

    void setBlinded(GameUnit unit, boolean blinded, long endTime);

    void setDisarmed(GameUnit unit, boolean disarmed, long endTime);

    void setEmitPosOffset(GameUnit unit, Vector3 emitPosOffset);

    void setOnHitPosOffset(GameUnit unit, Vector3 onHitPosOffset);

    void setLifeSteal(GameUnit unit, float lifeSteal);

    void setSpellVamp(GameUnit unit, float spellVamp);

    void setUnderControl(GameUnit unit, boolean underControl);

    void setSummonTotalLife(GameUnit unit, int totalLifeTimeMs, long nowMillis);

    void updateShieldState(GameUnit unit, long currentTimeMillis);

    void setTarget(GameUnit unit, GameUnit target, GameUnitTableAccess gameUnitTableAccess);

    void addListener(GameUnit unit, GameUnitListener listener);

    void setAiController(GameUnit unit, AiBehaviorAccess controller);

    void setCollisionRadius(GameUnit unit, double collisionRadius);

    void setImpactType(GameUnit unit, ImpactType impactType);

    void setImpactGroupId(GameUnit unit, ImpactGroup impactGroup);

    void setLockedTargetObjGuid(GameUnit unit, long targetObjGuid);

    void setSkillSyncState(GameUnit unit, SkillState state, int skillId, long targetGuid);

}
