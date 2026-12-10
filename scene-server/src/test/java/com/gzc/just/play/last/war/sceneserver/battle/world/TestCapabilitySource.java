package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 测试能力源：把 {@link BattleCapabilityBundle} 与 {@link BattleGuideAccess} 的全部窄接口方法
 * 逐字委托回本场战斗根对象，作为单位单字段句柄与装配层注入源。
 *
 * <p>阶段 v3 声明层断链：本类只承接「对外发布能力」职责，自身无业务实现体、不持有根对象以外的
 * 运行态；门禁、子类覆写、自调用重载与 {@code bindBattleContext(this, ...)} 语义全部由根对象保持。
 * 早构造、只依赖根对象，运行期经 {@code session.attachServices} 解引用晚构造 service，编译期 DAG 零环。
 * 由 {@code BattleAssembler} 装配，不入编译期 Dagger 图。
 */
public class TestCapabilitySource implements BattleCombatAccess, BattleMovementAccess, BattleUnitBehaviorAccess,
    BattleUnitLookup, BattleUnitSpaceLookup, BattleMessageGateway, BattlePlayerIntentLookup, BattleIdentityAccess,
    BattleConfigLookup, BattleRobotSkillMemoryAccess, BattleEffectChainAccess, BattleLifecycleAccess,
    BattleNotifyGateway, BattleOutboundGateway, BattleGuideAccess, BattleCommandAccess {

    /** 能力发布目标：本场战斗根对象，运行期即 GuideBattleSession 实例（保留多态语义）。 */
    private final BattleSession session;

    /** 显式能力后端：避免测试子类覆写 getCapabilityBundle 时形成自委托环。 */
    private final BattleCapabilityBundle backend;

    /** 测试子类覆写模式：桥接方法委托回 session 以保留多态，其余能力方法走能力域集合。 */
    private final boolean bridgeToSession;

    /** 装配承载者分派：能力方法委托到根对象装配 getter（真实业务链测试用）。 */
    private final boolean useCarriers;

    /**
     * 由装配器在构造器最早期构造，仅依赖战斗根对象。
     *
     * @param session 本场战斗根对象
     */
    public TestCapabilitySource(BattleSession session) {
        this(session, null);
    }

    public TestCapabilitySource(BattleSession session, BattleCapabilityBundle backend) {
        this(session, backend, false, false);
    }

    public TestCapabilitySource(BattleSession session, BattleCapabilityBundle backend, boolean bridgeToSession) {
        this(session, backend, bridgeToSession, false);
    }

    public TestCapabilitySource(BattleSession session, BattleCapabilityBundle backend,
        boolean bridgeToSession, boolean useCarriers) {
        this.session = session;
        this.backend = backend;
        this.bridgeToSession = bridgeToSession;
        this.useCarriers = useCarriers;
    }

    private BattleCapabilityBundle bundle() {
        return backend != null ? backend : session.getCapabilityBundle();
    }

    @Override
    public void activate(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().activate(unit);
        } else {
            bundle().activate(unit);
        }
    }

    @Override
    public void addAssist(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addAssist(unit);
        } else {
            bundle().addAssist(unit);
        }
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addAttackSpeed(unit, value);
        } else {
            bundle().addAttackSpeed(unit, value);
        }
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis) {
        if (bridgeToSession) {
            session.addEffect(effect, nowMillis);
        } else {
            bundle().addEffect(effect, nowMillis);
        }
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        if (bridgeToSession) {
            session.addEffect(effect, nowMillis, triggerDelayOverrideMs);
        } else {
            bundle().addEffect(effect, nowMillis, triggerDelayOverrideMs);
        }
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        if (bridgeToSession) {
            session.addEffectsFromCfg(effectIds, caster, targets, nowMillis);
        } else {
            bundle().addEffectsFromCfg(effectIds, caster, targets, nowMillis);
        }
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit) {
        if (bridgeToSession) {
            session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
        } else {
            bundle().addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
        }
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit, Skill sourceSkill) {
        if (bridgeToSession) {
            session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
        } else {
            bundle().addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
        }
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        if (bridgeToSession) {
            session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
        } else {
            bundle().addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
        }
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
            long nowMillis) {
        if (bridgeToSession) {
            session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
        } else {
            bundle().addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
        }
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
            long nowMillis, GameUnit startSkillUnit) {
        if (bridgeToSession) {
            session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit);
        } else {
            bundle().addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit);
        }
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
            long nowMillis, GameUnit startSkillUnit, Skill sourceSkill) {
        if (bridgeToSession) {
            session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill);
        } else {
            bundle().addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill);
        }
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
            long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        if (bridgeToSession) {
            session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
        } else {
            bundle().addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
        }
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        bundle().addHeroAssist(heroObjGuid);
    }

    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addKill(unit, victim);
        } else {
            bundle().addKill(unit, victim);
        }
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addKillNPC(unit);
        } else {
            bundle().addKillNPC(unit);
        }
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addKillStreak(unit);
        } else {
            bundle().addKillStreak(unit);
        }
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addMagicAttack(unit, value);
        } else {
            bundle().addMagicAttack(unit, value);
        }
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addMagicDefense(unit, value);
        } else {
            bundle().addMagicDefense(unit, value);
        }
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addMoveSpeed(unit, value);
        } else {
            bundle().addMoveSpeed(unit, value);
        }
    }

    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addPhysicalAttack(unit, value);
        } else {
            bundle().addPhysicalAttack(unit, value);
        }
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().addPhysicalDefense(unit, value);
        } else {
            bundle().addPhysicalDefense(unit, value);
        }
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        if (useCarriers) {
            session.getPartialGateway().allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
        } else {
            bundle().allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
        }
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().applyBuyRebornSuccess(unit, cost);
        } else {
            bundle().applyBuyRebornSuccess(unit, cost);
        }
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().applyOccupyPathMoveIfNeeded(unit);
        } else {
            bundle().applyOccupyPathMoveIfNeeded(unit);
        }
    }

    @Override
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis, long durationMillis, boolean stackable) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
        } else {
            bundle().applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
        }
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        if (useCarriers) {
            session.getPartialGateway().beginReliving(unit, reliveEndTimeMillis);
        } else {
            bundle().beginReliving(unit, reliveEndTimeMillis);
        }
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
        } else {
            bundle().bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
        }
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().calculateBattlePower(unit);
        } else {
            return bundle().calculateBattlePower(unit);
        }
    }

    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().changePersonalCp(unit, delta);
        } else {
            return bundle().changePersonalCp(unit, delta);
        }
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().changeTeamCp(unit, delta);
        } else {
            return bundle().changeTeamCp(unit, delta);
        }
    }

    @Override
    public void checkDeadState(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().checkDeadState(unit);
        } else {
            bundle().checkDeadState(unit);
        }
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().checkFuryRunTimeout(unit, currentTime);
        } else {
            return bundle().checkFuryRunTimeout(unit, currentTime);
        }
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        if (useCarriers) {
            return session.getPartialGateway().checkObjCanBeHurt(beHurtObj, atkObj);
        } else {
            return bundle().checkObjCanBeHurt(beHurtObj, atkObj);
        }
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().classifyHurtSourceType(attacker);
        } else {
            return bundle().classifyHurtSourceType(attacker);
        }
    }

    @Override
    public void clearAutoAttack(long playerId) {
        if (bridgeToSession) {
            session.getCommandAccess().clearAutoAttack(playerId);
        } else {
            bundle().clearAutoAttack(playerId);
        }
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().clearGoodsSlot(unit, pos);
        } else {
            bundle().clearGoodsSlot(unit, pos);
        }
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().clearHoldNpcState(unit);
        } else {
            bundle().clearHoldNpcState(unit);
        }
    }

    @Override
    public void clearMoveByPath(long playerId) {
        if (bridgeToSession) {
            session.getCommandAccess().clearMoveByPath(playerId);
        } else {
            bundle().clearMoveByPath(playerId);
        }
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().clearRecentDamageTakenRecords(unit);
        } else {
            bundle().clearRecentDamageTakenRecords(unit);
        }
    }

    @Override
    public void clearShield(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().clearShield(unit);
        } else {
            bundle().clearShield(unit);
        }
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().clearSkillSyncState(unit);
        } else {
            bundle().clearSkillSyncState(unit);
        }
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        if (bridgeToSession) {
            session.getCommandAccess().clearWantUseSkill(playerId);
        } else {
            bundle().clearWantUseSkill(playerId);
        }
    }

    @Override
    public void completeLoading(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().completeLoading(unit);
        } else {
            bundle().completeLoading(unit);
        }
    }

    @Override
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().consumeHealth(unit, amount, reason);
        } else {
            return bundle().consumeHealth(unit, amount, reason);
        }
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        if (useCarriers) {
            return session.getNotifyGateway().createUnitBroadcastListener(objGuid);
        } else {
            return bundle().createUnitBroadcastListener(objGuid);
        }
    }

    @Override
    public void deactivate(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().deactivate(unit);
        } else {
            bundle().deactivate(unit);
        }
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().demoteRobotAi(unit);
        } else {
            bundle().demoteRobotAi(unit);
        }
    }

    @Override
    public void destroy(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().destroy(unit);
        } else {
            bundle().destroy(unit);
        }
    }

    @Override
    public void die(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().die(unit);
        } else {
            bundle().die(unit);
        }
    }

    @Override
    public void die(GameUnit unit, GameUnit killer) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().die(unit, killer);
        } else {
            bundle().die(unit, killer);
        }
    }

    @Override
    public void disableAI(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().disableAI(unit);
        } else {
            bundle().disableAI(unit);
        }
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        if (bridgeToSession) {
            session.getCommandAccess().disableGuideBornSoldierByCloseStep(closeStepId);
        } else {
            bundle().disableGuideBornSoldierByCloseStep(closeStepId);
        }
    }

    @Override
    public void enableAI(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().enableAI(unit);
        } else {
            bundle().enableAI(unit);
        }
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        if (useCarriers) {
            return session.getPartialGateway().enableGuideBattleEventRule();
        } else {
            return bundle().enableGuideBattleEventRule();
        }
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        if (bridgeToSession) {
            session.getCommandAccess().enableGuideBornSoldierByStep(mapId, stepId);
        } else {
            bundle().enableGuideBornSoldierByStep(mapId, stepId);
        }
    }

    @Override
    public void endReliving(GameUnit unit) {
        if (useCarriers) {
            session.getPartialGateway().endReliving(unit);
        } else {
            bundle().endReliving(unit);
        }
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().ensureRobotAi(unit);
        } else {
            return bundle().ensureRobotAi(unit);
        }
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().gainExperience(unit, amount);
        } else {
            bundle().gainExperience(unit, amount);
        }
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().gainGold(unit, amount);
        } else {
            bundle().gainGold(unit, amount);
        }
    }

    @Override
    public BattleAiFactory getAiFactory() {
        if (useCarriers) {
            return session.getPartialGateway().getAiFactory();
        } else {
            return bundle().getAiFactory();
        }
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        if (useCarriers) {
            return session.getLookupGateway().getAllUnits();
        } else {
            return bundle().getAllUnits();
        }
    }

    @Override
    public AltarBornNpcConfigManager getAltarBornNpcConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getAltarBornNpcConfig();
        } else {
            return bundle().getAltarBornNpcConfig();
        }
    }

    @Override
    public long getBattleId() {
        if (useCarriers) {
            return session.getLookupGateway().getBattleId();
        } else {
            return bundle().getBattleId();
        }
    }

    @Override
    public BattleInfo getBattleInfo() {
        if (useCarriers) {
            return session.getLookupGateway().getBattleInfo();
        } else {
            return bundle().getBattleInfo();
        }
    }

    @Override
    public BattleOutbound getBattleOutboundInternal() {
        return session.getBattleOutboundInternal();
    }

    @Override
    public BattleUnicastOutbound getBattleUnicastOutboundInternal() {
        return session.getBattleUnicastOutboundInternal();
    }

    @Override
    public CommonWildMonsterConfigManager getCommonWildMonsterConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getCommonWildMonsterConfig();
        } else {
            return bundle().getCommonWildMonsterConfig();
        }
    }

    @Override
    public long getCreationTime() {
        if (useCarriers) {
            return session.getLookupGateway().getCreationTime();
        } else {
            return bundle().getCreationTime();
        }
    }

    @Override
    public long getCurrentBattleTimeMillis() {
        if (useCarriers) {
            return session.getLookupGateway().getCurrentBattleTimeMillis();
        } else {
            return bundle().getCurrentBattleTimeMillis();
        }
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        if (useCarriers) {
            return session.getPartialGateway().getEffectFactory();
        } else {
            return bundle().getEffectFactory();
        }
    }

    @Override
    public UnitCapabilityProvider capabilityProvider() {
        return bundle().capabilityProvider();
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return session.getFinishRules();
    }

    @Override
    public Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid, boolean checkStatic,
            boolean checkDynamic) {
        if (useCarriers) {
            return session.getPartialGateway().getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic,
                checkDynamic);
        } else {
            return bundle().getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
        }
    }

    @Override
    public GuideBornNpcConfigManager getGuideBornNpcConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getGuideBornNpcConfig();
        } else {
            return bundle().getGuideBornNpcConfig();
        }
    }

    @Override
    public GuideHurtBuildConfigManager getGuideHurtBuildConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getGuideHurtBuildConfig();
        } else {
            return bundle().getGuideHurtBuildConfig();
        }
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        if (useCarriers) {
            return session.getPartialGateway().getHeroRuntime(heroObjGuid);
        } else {
            return bundle().getHeroRuntime(heroObjGuid);
        }
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        return session.getLockedTarget(playerGuid);
    }

    @Override
    public MapBaseConfigManager getMapBaseConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getMapBaseConfig();
        } else {
            return bundle().getMapBaseConfig();
        }
    }

    @Override
    public Integer getMapId() {
        if (useCarriers) {
            return session.getLookupGateway().getMapId();
        } else {
            return bundle().getMapId();
        }
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return session.getMapNpcManager();
    }

    @Override
    public MapObjConfigManager getMapObjConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getMapObjConfig();
        } else {
            return bundle().getMapObjConfig();
        }
    }

    @Override
    public GridNavMap getNavMap() {
        return session.getNavMap();
    }

    @Override
    public BattleNotifyService getNotifyService() {
        if (useCarriers) {
            return session.getNotifyGateway().getNotifyService();
        } else {
            return bundle().getNotifyService();
        }
    }

    @Override
    public PassiveSkillConfigManager getPassiveSkillConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getPassiveSkillConfig();
        } else {
            return bundle().getPassiveSkillConfig();
        }
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return session.getPassiveSkillManager();
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        if (useCarriers) {
            return session.getLookupGateway().getPlayerHeroObjGuid(playerGuid);
        } else {
            return bundle().getPlayerHeroObjGuid(playerGuid);
        }
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        if (useCarriers) {
            return session.getLookupGateway().getPlayerToHeroObjGuidMap();
        } else {
            return bundle().getPlayerToHeroObjGuidMap();
        }
    }

    @Override
    public Random getRandom() {
        if (useCarriers) {
            return session.getLookupGateway().getRandom();
        } else {
            return bundle().getRandom();
        }
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
        } else {
            return bundle().getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
        }
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs,
                nowMillis);
        } else {
            return bundle().getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs, nowMillis);
        }
    }

    @Override
    public RobotAiConfigManager getRobotAiConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getRobotAiConfig();
        } else {
            return bundle().getRobotAiConfig();
        }
    }

    @Override
    public SightSystem getSightSystem() {
        if (useCarriers) {
            return session.getPartialGateway().getSightSystem();
        } else {
            return bundle().getSightSystem();
        }
    }

    @Override
    public SkillConfigManager getSkillConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getSkillConfig();
        } else {
            return bundle().getSkillConfig();
        }
    }

    @Override
    public SkillManager getSkillManager(long objGuid) {
        if (useCarriers) {
            return session.getLookupGateway().getSkillManager(objGuid);
        } else {
            return bundle().getSkillManager(objGuid);
        }
    }

    @Override
    public StatusEffectManager getStatusEffectManager(long objGuid) {
        if (useCarriers) {
            return session.getLookupGateway().getStatusEffectManager(objGuid);
        } else {
            return bundle().getStatusEffectManager(objGuid);
        }
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        if (useCarriers) {
            return session.getLookupGateway().getUnit(objGuid);
        } else {
            return bundle().getUnit(objGuid);
        }
    }

    @Override
    public UnitConfigManager getUnitConfig() {
        if (useCarriers) {
            return session.getConfigLookup().getUnitConfig();
        } else {
            return bundle().getUnitConfig();
        }
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        if (useCarriers) {
            return session.getPartialGateway().getUnitFactory();
        } else {
            return bundle().getUnitFactory();
        }
    }

    @Override
    public void heal(GameUnit unit, int amount) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().heal(unit, amount);
        } else {
            bundle().heal(unit, amount);
        }
    }

    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().heartBeat(unit, currentTime, tickSpan);
        } else {
            bundle().heartBeat(unit, currentTime, tickSpan);
        }
    }

    @Override
    public void initialize(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().initialize(unit);
        } else {
            bundle().initialize(unit);
        }
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        if (bridgeToSession) {
            return session.isAutoAttacking(playerId);
        } else {
            return bundle().isAutoAttacking(playerId);
        }
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        if (useCarriers) {
            return session.getLookupGateway().isPlayerObserver(playerGuid);
        } else {
            return bundle().isPlayerObserver(playerGuid);
        }
    }

    @Override
    public void levelUp(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().levelUp(unit);
        } else {
            bundle().levelUp(unit);
        }
    }

    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().markPathFindFailed(unit, nowMillis);
        } else {
            bundle().markPathFindFailed(unit, nowMillis);
        }
    }

    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().modifyAttribute(unit, type, delta);
        } else {
            bundle().modifyAttribute(unit, type, delta);
        }
    }

    @Override
    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().moveToPosition(unit, targetX, targetZ, speed);
        } else {
            bundle().moveToPosition(unit, targetX, targetZ, speed);
        }
    }

    @Override
    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path, double targetX, double targetZ,
            double speed) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().moveToPositionWithPath(unit, path, targetX, targetZ, speed);
        } else {
            bundle().moveToPositionWithPath(unit, path, targetX, targetZ, speed);
        }
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyAttackSpeed(unit, multiplier);
        } else {
            bundle().multiplyAttackSpeed(unit, multiplier);
        }
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyMagicAttack(unit, multiplier);
        } else {
            bundle().multiplyMagicAttack(unit, multiplier);
        }
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyMagicDefense(unit, multiplier);
        } else {
            bundle().multiplyMagicDefense(unit, multiplier);
        }
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyMoveSpeed(unit, multiplier);
        } else {
            bundle().multiplyMoveSpeed(unit, multiplier);
        }
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyPhysicalAttack(unit, multiplier);
        } else {
            bundle().multiplyPhysicalAttack(unit, multiplier);
        }
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().multiplyPhysicalDefense(unit, multiplier);
        } else {
            bundle().multiplyPhysicalDefense(unit, multiplier);
        }
    }

    @Override
    public int nextRandomInt(int bound) {
        if (useCarriers) {
            return session.getLookupGateway().nextRandomInt(bound);
        } else {
            return bundle().nextRandomInt(bound);
        }
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        if (useCarriers) {
            return session.getPartialGateway().nextStaticNpcObjGuid(objIdx);
        } else {
            return bundle().nextStaticNpcObjGuid(objIdx);
        }
    }

    @Override
    public long nextSummonObjGuid() {
        if (useCarriers) {
            return session.getLookupGateway().nextSummonObjGuid();
        } else {
            return bundle().nextSummonObjGuid();
        }
    }

    @Override
    public int nextUniqueEffectId() {
        if (useCarriers) {
            return session.getLookupGateway().nextUniqueEffectId();
        } else {
            return bundle().nextUniqueEffectId();
        }
    }

    @Override
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        if (useCarriers) {
            session.getNotifyGateway().notifyAltarBSIco(altarGuid, objType, opType);
        } else {
            bundle().notifyAltarBSIco(altarGuid, objType, opType);
        }
    }

    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
        } else {
            bundle().notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
        }
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        if (useCarriers) {
            session.getNotifyGateway().notifyBlastHurt(objGuid, blastHp);
        } else {
            bundle().notifyBlastHurt(objGuid, blastHp);
        }
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        if (useCarriers) {
            session.getNotifyGateway().notifyBornSoler(objGuid, objType, campId, bornPos);
        } else {
            bundle().notifyBornSoler(objGuid, objType, campId, bornPos);
        }
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        if (bridgeToSession) {
            session.notifyCurCp(targetGuid, personCp, teamCp);
        } else {
            if (useCarriers) {
                session.getNotifyGateway().notifyCurCp(targetGuid, personCp, teamCp);
            } else {
                bundle().notifyCurCp(targetGuid, personCp, teamCp);
            }
        }
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        if (useCarriers) {
            session.getNotifyGateway().notifyFuryStateChanged(heroObjGuid);
        } else {
            bundle().notifyFuryStateChanged(heroObjGuid);
        }
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        if (useCarriers) {
            session.getNotifyGateway().notifyHeroInfoChanged(heroObjGuid);
        } else {
            bundle().notifyHeroInfoChanged(heroObjGuid);
        }
    }

    @Override
    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        if (bridgeToSession) {
            session.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
        } else {
            if (useCarriers) {
                session.getNotifyGateway().notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
            } else {
                bundle().notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
            }
        }
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillInfoChanged(heroObjGuid);
        } else {
            bundle().notifySkillInfoChanged(heroObjGuid);
        }
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
        } else {
            bundle().notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
        }
    }

    @Override
    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
        } else {
            bundle().notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
        }
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelPurification(guid, targetGuid, effectId);
        } else {
            bundle().notifySkillModelPurification(guid, targetGuid, effectId);
        }
    }

    @Override
    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
        } else {
            bundle().notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
        }
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        if (bridgeToSession) {
            session.notifySkillModelRangeEnd(guid, uniqueId);
        } else {
            bundle().notifySkillModelRangeEnd(guid, uniqueId);
        }
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        bundle().notifySkillModelRangeEnd(guid, uniqueId, pos);
    }

    @Override
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
        } else {
            bundle().notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
        }
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelStartForceMoveStop(guid, effectId, pos);
        } else {
            bundle().notifySkillModelStartForceMoveStop(guid, effectId, pos);
        }
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos, Vector3 beginDir,
            Position tarPos) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir,
                tarPos);
        } else {
            bundle().notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
        }
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        if (useCarriers) {
            return session.getNotifyGateway().notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
        } else {
            return bundle().notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
        }
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId,
            boolean useCasterPosAsStartPoint) {
        if (useCarriers) {
            return session.getNotifyGateway().notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
        } else {
            return bundle().notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
        }
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        if (useCarriers) {
            session.getNotifyGateway().notifySkillModelStopLink(anchorGuid, uniqueId);
        } else {
            bundle().notifySkillModelStopLink(anchorGuid, uniqueId);
        }
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs, Position pos,
            Vector3 dir) {
        if (useCarriers) {
            session.getNotifyGateway().notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
        } else {
            bundle().notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
        }
    }

    @Override
    public void onDeath(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().onDeath(unit);
        } else {
            bundle().onDeath(unit);
        }
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        if (useCarriers) {
            session.getPartialGateway().onGuideHeroDead(heroObjGuid);
        } else {
            bundle().onGuideHeroDead(heroObjGuid);
        }
    }

    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().onHeartBeat(unit, currentTime, deltaTime);
        } else {
            bundle().onHeartBeat(unit, currentTime, deltaTime);
        }
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return bundle().rebornHero(heroObjGuid);
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
        } else {
            bundle().recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
        }
    }

    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().recordKillIfNeeded(unit, attacker, beforeHp, died);
        } else {
            bundle().recordKillIfNeeded(unit, attacker, beforeHp, died);
        }
    }

    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().recoverHealth(unit, currentTime, deltaTime);
        } else {
            bundle().recoverHealth(unit, currentTime, deltaTime);
        }
    }

    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().recoverMana(unit, currentTime, deltaTime);
        } else {
            bundle().recoverMana(unit, currentTime, deltaTime);
        }
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num,
            boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        if (bridgeToSession) {
            session.getCommandAccess().registerCommonWildMonsterSpawnPoint(pointId, level,
                npcTypeIds, num, random, bornPos, bornDir,
            refreshTimeMillis);
        } else {
            bundle().registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds, num, random, bornPos, bornDir,
            refreshTimeMillis);
        }
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        if (bridgeToSession) {
            return session.getCommandAccess().registerUnit(unit);
        } else {
            return bundle().registerUnit(unit);
        }
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        if (bridgeToSession) {
            session.requestBattleFinish(winnerCamp, reason);
        } else {
            bundle().requestBattleFinish(winnerCamp, reason);
        }
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().resetFuryOnEnterBattle(unit);
        } else {
            bundle().resetFuryOnEnterBattle(unit);
        }
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().resetGoodsStateAt(unit, pos);
        } else {
            bundle().resetGoodsStateAt(unit, pos);
        }
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().resetKillStreak(unit);
        } else {
            bundle().resetKillStreak(unit);
        }
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        if (useCarriers) {
            return session.getPartialGateway().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
        } else {
            return bundle().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
        }
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
            int maxRadiusCells) {
        if (useCarriers) {
            return session.getPartialGateway().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic,
                maxRadiusCells);
        } else {
            return bundle().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
        }
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
            boolean checkStatic, boolean checkDynamic) {
        if (useCarriers) {
            return session.getPartialGateway().resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic,
                checkDynamic);
        } else {
            return bundle().resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
        }
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().resolveAiKind(unit);
        } else {
            return bundle().resolveAiKind(unit);
        }
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        if (useCarriers) {
            return session.getPartialGateway().resolveMasterAsHeroForEffects(master);
        } else {
            return bundle().resolveMasterAsHeroForEffects(master);
        }
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        if (useCarriers) {
            return session.getLookupGateway().resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        } else {
            return bundle().resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        }
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().restoreHealth(unit, amount);
        } else {
            bundle().restoreHealth(unit, amount);
        }
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().restoreHealth(unit, amount, reason);
        } else {
            bundle().restoreHealth(unit, amount, reason);
        }
    }

    @Override
    public void restoreMana(GameUnit unit, int amount) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().restoreMana(unit, amount);
        } else {
            bundle().restoreMana(unit, amount);
        }
    }

    @Override
    public void revive(GameUnit unit, int healthPercent) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().revive(unit, healthPercent);
        } else {
            bundle().revive(unit, healthPercent);
        }
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().reviveHero(unit, healthPercent);
        } else {
            bundle().reviveHero(unit, healthPercent);
        }
    }

    @Override
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().reviveTo(unit, targetHp, targetMp);
        } else {
            bundle().reviveTo(unit, targetHp, targetMp);
        }
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        if (useCarriers) {
            return session.getLookupGateway().robotSkillMemoryStore();
        } else {
            return bundle().robotSkillMemoryStore();
        }
    }

    @Override
    public void selectHero(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().selectHero(unit);
        } else {
            bundle().selectHero(unit);
        }
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (useCarriers) {
            session.getNotifyGateway().sendAltarIconSnapshotToWatcher(watcherGuid, unit);
        } else {
            bundle().sendAltarIconSnapshotToWatcher(watcherGuid, unit);
        }
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (useCarriers) {
            session.getNotifyGateway().sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
        } else {
            bundle().sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
        }
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        if (bridgeToSession) {
            session.sendMsgToAllWatcher(msg, msgId);
        } else {
            if (useCarriers) {
                session.getNotifyGateway().sendMsgToAllWatcher(msg, msgId);
            } else {
                bundle().sendMsgToAllWatcher(msg, msgId);
            }
        }
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToAllWatcher(objGuid, msg, msgId);
        } else {
            bundle().sendMsgToAllWatcher(objGuid, msg, msgId);
        }
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToAllWatcher(msg, msgId, delayTimeMs);
        } else {
            bundle().sendMsgToAllWatcher(msg, msgId, delayTimeMs);
        }
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
        } else {
            bundle().sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
        }
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToOB(msg, msgId);
        } else {
            bundle().sendMsgToOB(msg, msgId);
        }
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
        } else {
            bundle().sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
        }
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToWatchers(msg, msgId, watcherGuids);
        } else {
            bundle().sendMsgToWatchers(msg, msgId, watcherGuids);
        }
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
        } else {
            bundle().sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
        }
    }

    @Override
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId, Set<Long> watcherGuids,
            long delayTimeMs) {
        if (useCarriers) {
            session.getNotifyGateway().sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
        } else {
            bundle().sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
        }
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (useCarriers) {
            session.getNotifyGateway().sendStateSnapshotToWatcher(watcherGuid, unit);
        } else {
            bundle().sendStateSnapshotToWatcher(watcherGuid, unit);
        }
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        if (useCarriers) {
            session.getNotifyGateway().sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
        } else {
            bundle().sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
        }
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        if (bridgeToSession) {
            session.getCommandAccess().setAutoAttack(playerId, targetObjGuid, nowMillis);
        } else {
            bundle().setAutoAttack(playerId, targetObjGuid, nowMillis);
        }
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        bundle().setBattleRushDelayMillis(battleRushDelayMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (bridgeToSession) {
            session.getCommandAccess().setCommonWildMonsterLevelDelay(level, delayMillis);
        } else {
            bundle().setCommonWildMonsterLevelDelay(level, delayMillis);
        }
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        if (useCarriers) {
            session.getPartialGateway().setGuideHeroInvincible(heroObjGuid, invincible);
        } else {
            bundle().setGuideHeroInvincible(heroObjGuid, invincible);
        }
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        if (bridgeToSession) {
            session.getCommandAccess().setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
        } else {
            bundle().setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
        }
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        if (bridgeToSession) {
            session.setNavMap(navMap);
        } else {
            bundle().setNavMap(navMap);
        }
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().spendGold(unit, amount);
        } else {
            return bundle().spendGold(unit, amount);
        }
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().startForceMove(unit, direction, speed, durationMillis);
        } else {
            bundle().startForceMove(unit, direction, speed, durationMillis);
        }
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis, boolean ifImpact) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().startForceMove(unit, direction, speed, durationMillis, ifImpact);
        } else {
            bundle().startForceMove(unit, direction, speed, durationMillis, ifImpact);
        }
    }

    @Override
    public void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed, long durationMillis,
            boolean ifImpact, MoveHolder holder) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().startForceMove(unit, effectId, direction, speed, durationMillis,
                ifImpact, holder);
        } else {
            bundle().startForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
        }
    }

    @Override
    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().startMove(unit, direction, speed);
        } else {
            bundle().startMove(unit, direction, speed);
        }
    }

    @Override
    public void stopMove(GameUnit unit) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().stopMove(unit);
        } else {
            bundle().stopMove(unit);
        }
    }

    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().stopMove(unit, finished);
        } else {
            bundle().stopMove(unit, finished);
        }
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        if (bridgeToSession) {
            return session.submitMessage(playerId, messageId, messageBytes);
        } else {
            return bundle().submitMessage(playerId, messageId, messageBytes);
        }
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return bundle().submitMessage(playerId, messageId, messageBytes, ctx);
    }

    @Override
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
        } else {
            return bundle().sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
        }
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return bundle().supportsGuideBattleSpecialization();
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().swapGoodsSlots(unit, fromPos, toPos);
        } else {
            bundle().swapGoodsSlots(unit, fromPos, toPos);
        }
    }

    @Override
    public void takeDamage(GameUnit unit, int damage) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().takeDamage(unit, damage);
        } else {
            bundle().takeDamage(unit, damage);
        }
    }

    @Override
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().takeDamage(unit, damage, attacker);
        } else {
            bundle().takeDamage(unit, damage, attacker);
        }
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().takeFinalDamage(unit, damage);
        } else {
            bundle().takeFinalDamage(unit, damage);
        }
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().takeFinalDamage(unit, damage, attacker);
        } else {
            bundle().takeFinalDamage(unit, damage, attacker);
        }
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            int rawHurtValue) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
                rawHurtValue);
        } else {
            return bundle().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, rawHurtValue);
        }
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            boolean critical, int rawHurtValue) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
                critical, rawHurtValue);
        } else {
            return bundle().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue);
        }
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            boolean critical, int rawHurtValue, long currentTimeMillis) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
                critical, rawHurtValue,
            currentTimeMillis);
        } else {
            return bundle().takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue,
            currentTimeMillis);
        }
    }

    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().teleportTo(unit, dst);
        } else {
            bundle().teleportTo(unit, dst);
        }
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().tryEnterFuryRunState(unit);
        } else {
            return bundle().tryEnterFuryRunState(unit);
        }
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().tryEnterFuryRunState(unit, currentTime);
        } else {
            return bundle().tryEnterFuryRunState(unit, currentTime);
        }
    }

    @Override
    public boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
            long durationMillis, boolean ifImpact, MoveHolder holder) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().tryStartForceMove(unit, effectId, direction, speed,
                durationMillis, ifImpact, holder);
        } else {
            return bundle().tryStartForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
        }
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        if (useCarriers) {
            return session.getUnitCapabilityGateway().unbindGoodsPassiveUniqueId(unit, passiveSkillId);
        } else {
            return bundle().unbindGoodsPassiveUniqueId(unit, passiveSkillId);
        }
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (bridgeToSession) {
            session.getCommandAccess().updateHeroPos(heroObjGuid, x, z, angle);
        } else {
            bundle().updateHeroPos(heroObjGuid, x, z, angle);
        }
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        if (useCarriers) {
            session.getUnitCapabilityGateway().updateMove(unit, currentTime, deltaTime);
        } else {
            bundle().updateMove(unit, currentTime, deltaTime);
        }
    }
    @Override
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        session.getCommandAccess().setPlayerIsAi(playerGuid, isAi);
    }

    @Override
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        session.getCommandAccess().updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }

    @Override
    public void sendReconnectWorldSnapshots(long playerGuid) {
        session.getCommandAccess().sendReconnectWorldSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroPrivateSnapshots(long playerGuid) {
        session.getCommandAccess().sendReconnectHeroPrivateSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroFurySnapshots(long playerGuid) {
        session.getCommandAccess().sendReconnectHeroFurySnapshots(playerGuid);
    }

    @Override
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        session.getCommandAccess().bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }

    @Override
    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        session.getCommandAccess().initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }

    @Override
    public void setWantUseSkill(long playerId,
        int skillId,
        long targetObjGuid,
        double targetX,
        double targetZ,
        long nowMillis) {
        session.getCommandAccess().setWantUseSkill(playerId, skillId, targetObjGuid, targetX, targetZ, nowMillis);
    }

    @Override
    public void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis) {
        session.getCommandAccess().refreshWantUseSkillMoveTarget(playerId, targetX, targetZ, nowMillis);
    }

    @Override
    public void setStandAttack(long playerId, long nowMillis) {
        session.getCommandAccess().setStandAttack(playerId, nowMillis);
    }

    @Override
    public void clearStandAttack(long playerId) {
        session.getCommandAccess().clearStandAttack(playerId);
    }

    @Override
    public void unregisterUnit(long objGuid, String reason) {
        session.getCommandAccess().unregisterUnit(objGuid, reason);
    }

    @Override
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        session.getCommandAccess().bindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        session.getCommandAccess().unbindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        session.getCommandAccess().setLockedTarget(playerGuid, targetObjGuid);
    }

    @Override
    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        session.getCommandAccess().setPlayerObserver(playerGuid, isObserver);
    }
}
