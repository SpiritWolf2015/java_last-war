package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗命令入口能力域：承接原 BattleSession 的 28 个命令入口。
 *
 * <p>D4 门禁退场后，参数校验保留在承载者，能力直接委托到具名 service；
 * battle 逻辑层为单虚拟线程 actor，跨线程只经并发队列投递命令。
 */
public interface BattleCommandAccess {
    void setPlayerIsAi(long playerGuid, boolean isAi);
    void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled);
    void sendReconnectWorldSnapshots(long playerGuid);
    void sendReconnectHeroPrivateSnapshots(long playerGuid);
    void sendReconnectHeroFurySnapshots(long playerGuid);
    void bindPlayerHeroObjGuid(long playerId, long heroObjGuid);
    void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle);
    void updateHeroPos(long heroObjGuid, int x, int z, int angle);
    void setWantUseSkill(long playerId, int skillId, long targetObjGuid, double targetX,
        double targetZ, long nowMillis);
    void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis);
    void clearWantUseSkill(long playerId);
    void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis);
    void clearMoveByPath(long playerId);
    void setAutoAttack(long playerId, long targetObjGuid, long nowMillis);
    void clearAutoAttack(long playerId);
    void setStandAttack(long playerId, long nowMillis);
    void clearStandAttack(long playerId);
    boolean registerUnit(GameUnit unit);
    void unregisterUnit(long objGuid, String reason);
    void bindChildSightObject(long parentObjGuid, long childObjGuid);
    void unbindChildSightObject(long parentObjGuid, long childObjGuid);
    void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis);
    void setCommonWildMonsterLevelDelay(int level, long delayMillis);
    void enableGuideBornSoldierByStep(int mapId, int stepId);
    void disableGuideBornSoldierByCloseStep(int closeStepId);
    void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs);
    void setLockedTarget(long playerGuid, long targetObjGuid);
    void setPlayerObserver(long playerGuid, boolean isObserver);
}
