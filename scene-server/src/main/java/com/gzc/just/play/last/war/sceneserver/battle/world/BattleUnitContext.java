package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import java.util.Random;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗单位上下文：运行时动态对象经 GameUnit.getSession() 持有的一组能力契约。
 *
 * <p>对齐 design D5 / C++ CSSGameUnit 构造器带 CSSBattle*：单位持有战斗级引用是 C++ 原生形态，
 * 要收窄的是类型——从具体战斗根类收成单位实际需要的那组能力。
 * 由 BattleUnitContext 实现；运行时对象 SHALL 依赖本接口，SHALL NOT 直接依赖 BattleUnitContext。
 */
public interface BattleUnitContext extends BattleUnitLookup, BattlePlayerLookup, BattleOutboundGateway {

    UnitConfigManager getUnitConfig();

    SkillConfigManager getSkillConfig();

    RobotAiConfigManager getRobotAiConfig();

    PassiveSkillConfigManager getPassiveSkillConfig();

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes);

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx);

    long getBattleId();

    BattleInfo getBattleInfo();

    Integer getMapId();

    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
        int maxRadiusCells);

    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic);

    double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
        boolean checkStatic, boolean checkDynamic);

    Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic);

    void sendMsgToAllWatcher(long objGuid, Message msg, int msgId);

    void sendMsgToAllWatcher(Message msg, int msgId);

    void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs);

    void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs);

    void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed);

    void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos);

    void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos, Vector3 beginDir,
        Position tarPos);

    void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos);

    void notifySkillModelRangeEnd(long guid, int uniqueId);

    void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos);

    void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state);

    void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs, Position pos, Vector3 dir);

    long notifySkillModelStartLink(long guid,  Position beginPos, long targetGuid, int effectId, int uniqueId,
        boolean useCasterPosAsStartPoint);

    long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId);

    void notifySkillModelPurification(long guid, long targetGuid, int effectId);

    void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis);

    void notifyCurCp(long targetGuid, int personCp, int teamCp);

    void notifySkillInfoChanged(long heroObjGuid);

    boolean rebornHero(long heroObjGuid);

    long getCreationTime();

    long getCurrentBattleTimeMillis();

    HeroRuntime getHeroRuntime(long heroObjGuid);

    void clearWantUseSkill(long playerId);

    void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis);

    void clearMoveByPath(long playerId);

    void setAutoAttack(long playerId, long targetObjGuid, long nowMillis);

    boolean isAutoAttacking(long playerId);

    void clearAutoAttack(long playerId);

    boolean registerUnit(GameUnit unit);

    Random getRandom();

    int nextRandomInt(int bound);

    boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj);

    long nextSummonObjGuid();

    int nextUniqueEffectId();

    PassiveSkillManager getPassiveSkillManager();

    SightSystem getSightSystem();

    UnitRegistry getUnitRegistry();

    PlayerRegistry getPlayerRegistry();

    void addEffect(SkillEffect effect, long nowMillis);

    void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir);

    void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit);

    void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill);

    void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir);

    void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis);

    GameUnit resolveMasterAsHeroForEffects(GameUnit master);

    GameUnit getUnit(long objGuid);

    java.util.Collection<GameUnit> getAllUnits();

    SkillManager getSkillManager(long objGuid);

    Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid);

    boolean isPlayerObserver(long playerGuid);

    Long getLockedTarget(long playerGuid);
    void notifyBlastHurt(long objGuid, int blastHp);
    void notifySkillModelStopLink(long anchorGuid, int uniqueId);
    void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid);
    BattleUnitFactory getUnitFactory();
    BattleAiFactory getAiFactory();
    BattleSkillFactory getSkillFactory();
    BattleEffectFactory getEffectFactory();
    void updateHeroPos(long heroObjGuid, int x, int z, int angle);
    BattleFinishRulesService getFinishRules();
    void requestBattleFinish(int winnerCamp, String reason);
    MapObjConfigManager getMapObjConfig();
    AltarBornNpcConfigManager getAltarBornNpcConfig();
    CommonWildMonsterConfigManager getCommonWildMonsterConfig();
    BattleMapNpcManager getMapNpcManager();
    BattleNotifyService getNotifyService();
    GridNavMap getNavMap();
    void setNavMap(GridNavMap navMap);
    void notifyFuryStateChanged(long heroObjGuid);
    void addHeroAssist(long heroObjGuid);
    GameUnitListener createUnitBroadcastListener(long objGuid);
    void onGuideHeroDead(long heroObjGuid);
    long nextStaticNpcObjGuid(int objIdx);
    void setBattleRushDelayMillis(long battleRushDelayMillis);
    void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis);
    void setCommonWildMonsterLevelDelay(int level, long delayMillis);
    GuideHurtBuildConfigManager getGuideHurtBuildConfig();
    GuideBornNpcConfigManager getGuideBornNpcConfig();
    MapBaseConfigManager getMapBaseConfig();
    boolean supportsGuideBattleSpecialization();
    GuideBattleEventRule enableGuideBattleEventRule();
    void setGuideHeroInvincible(long heroObjGuid, boolean invincible);
    void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType);
    void enableGuideBornSoldierByStep(int mapId, int stepId);
    void disableGuideBornSoldierByCloseStep(int closeStepId);
}
