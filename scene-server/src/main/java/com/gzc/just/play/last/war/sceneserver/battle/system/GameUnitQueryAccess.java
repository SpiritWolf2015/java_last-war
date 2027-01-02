package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 战斗单位运行态查询的只读窄接口：由本场 GameUnitQueryService 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 service 实现类型。
 */
public interface GameUnitQueryAccess {

    Vector3 sanitizeOffset(Vector3 offset);

    Position applyPositionOffset(Position basePos, Vector3 offset);

    Position getEmitPosition(GameUnit unit);

    Position getOnHitPosition(GameUnit unit);

    double getSpeed(GameUnit unit);

    boolean isUnderControl(GameUnit unit);

    boolean isMoving(GameUnit unit);

    double getMoveSpeed(GameUnit unit);

    MoveMode getMoveMode(GameUnit unit);

    boolean isForceMoveImpact(GameUnit unit);

    int getForceMoveEffectId(GameUnit unit);

    boolean isForceMoveAppliedControl(GameUnit unit);

    GridNavMap getNavMap(GameUnit unit);

    double getCollisionRadius(GameUnit unit);

    int getSummonRestLifeTimeMs(GameUnit unit, long nowMillis);

    boolean isInSkillSyncState(GameUnit unit);

    double getAttribute(GameUnit unit, AttributeType type);

    int getLifeStealPermilleInt(GameUnit unit);

    int getSpellVampPermilleInt(GameUnit unit);

    boolean isInvisibleForSight(GameUnit unit);

    float getDirectionAngle(GameUnit unit);

    float getX(GameUnit unit);

    float getY(GameUnit unit);

    float getZ(GameUnit unit);

    BattleUnitSpaceLookup getUnitSpace(GameUnit unit);

    BattleMessageGateway getMessageGateway(GameUnit unit);

    BattlePlayerIntentLookup getPlayerIntent(GameUnit unit);

    BattleIdentityAccess getIdentity(GameUnit unit);

    BattleRobotSkillMemoryAccess getRobotSkillMemory(GameUnit unit);

    BattleEffectChainAccess getEffectChain(GameUnit unit);

    BattleNotifyGateway getNotifyGateway(GameUnit unit);

    UnitCapabilityProviderAccess capabilityOf(GameUnit unit);

    BuffManagerAccess getBuffManager(GameUnit unit);

    AiBehaviorAccess getAiController(GameUnit unit);

    BattleMovementAccess getMovementAccess(GameUnit unit);

    BattleUnitBehaviorAccess getBehaviorAccess(GameUnit unit);

    boolean isHero(GameUnit unit);

    boolean isNPC(GameUnit unit);

    boolean isSoldier(GameUnit unit);

    boolean isCasting(GameUnit unit);

    UnitMovementState getMovement(GameUnit unit);

    int getShieldValueRaw(GameUnit unit);

    boolean hasBuffType(GameUnit unit, BuffType buffType);

    boolean canAttemptPathFind(GameUnit unit, long nowMillis);

    boolean canRevealInvisibleForSight(GameUnit unit);

    float normalizePermille(float value);

}
