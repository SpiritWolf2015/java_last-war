package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * 技能效果工厂类
 *
 * 根据效果配置创建对应的效果实例
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class SkillEffectFactory implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SkillEffectFactory.class);

    /**
     * 创建技能效果
     */
    public SkillEffect createEffect(EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        if (config == null || caster == null || targets == null) {
            return null;
        }

        try {
            // 对齐 C++ `CSSEffectMgr::CanEffectBeTriggered`：按触发概率决定是否创建效果实例。
            // Java 侧 triggerChance 取值约定为 [0,1]。
            float chance = config.getTriggerChance();
            if (chance <= 0f) {
                return null;
            }
            BattleIdentityAccess identity = GameUnitService.getSession(caster);
            java.util.Random rng =
                (identity != null) ? identity.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
            if (chance < 1.0f && rng.nextFloat() > chance) {
                return null;
            }

            // triggerDelay/延迟命中：由 battle 级 EffectMgr 负责调度（waiting 队列 -> active 队列）。
            return createEffectInternal(config, caster, targets, currentTime);

        } catch (Exception e) {
            LOGGER.error("Failed to create skill effect: effectId={}, effectName={}",
                config.getEffectId(), config.getEffectName(), e);
            return null;
        }
    }

    /**
     * 创建“立即触发”的效果实例（不处理 triggerDelay）。
     */
    private SkillEffect createEffectInternal(EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        switch (config.getEffectType()) {
            case DAMAGE:
                return new DamageEffect(config, caster, targets, currentTime);

            case HEAL:
                return new HealEffect(config, caster, targets, currentTime);

            case BUFF:
            case DEBUFF:
            case CONTROL:

                // 统一走 BuffManager，确保：叠层/唯一性/驱散(PURIFY) 等语义在同一套实现里闭环。
                // 注意：BuffManager 的心跳由 battle tick 驱动。
                //
                // 关键差异：
                // - C++ `SSSkillEffect_Buf` 的 `asSkillEndModelList/asSkillIntervalModelList` 是跟随 Buff 实例生命周期触发。
                // - Java 侧 BUFF 效果本身只负责“创建 Buff 实例”，不应该立刻触发 endNext。
                return new SkillEffect(config, caster, targets, currentTime) {

                    @Override
                    public void begin() {
                        if (active || forceStop) {
                            return;
                        }
                        active = true;
                        lastUpdateTimeMillis = startTime;

                        // 1) 创建并应用 Buff 实例（每个目标一份）。
                        onBegin();

                        // 2) 对齐 C++：Begin 时触发 startModelList。
                        // 说明：正常情况下 BUFF 是“每个目标一个实例”，因此需要逐目标触发；
                        // 但为了兼容“空目标列表”的链式展开测试（以及部分无目标技能），空 targets 也允许触发一次。
                        if (config == null || caster == null || targets == null) {
                            return;
                        }
                        BattleEffectChainAccess effectChain = GameUnitService.getSession(caster);
                        if (effectChain == null) {
                            return;
                        }

                        if (targets.isEmpty()) {
                            if (config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                                effectChain.addEffectsFromNextCfgs(config.getStartNextEffects(), caster,
                                    targets, startTime, this.startSkillUnit, sourceSkill);
                            } else {
                                effectChain.addEffectsFromCfg(config.getStartNextEffectIds(), caster,
                                    targets, startTime, this.startSkillUnit, sourceSkill);
                            }
                            return;
                        }

                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }

                            GameUnit startSkillUnitForTarget = (this.startSkillUnit != null) ? this.startSkillUnit : t;
                            List<GameUnit> singletonTarget = java.util.Collections.singletonList(t);

                            if (config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                                effectChain.addEffectsFromNextCfgs(config.getStartNextEffects(), caster,
                                    singletonTarget, startTime, startSkillUnitForTarget, sourceSkill);
                            } else {
                                effectChain.addEffectsFromCfg(config.getStartNextEffectIds(), caster, singletonTarget,
                                    startTime, startSkillUnitForTarget, sourceSkill);
                            }
                        }

                    }

                    @Override
                    public void end() {
                        // Buff 生命周期由 BuffManager 接管：这里不触发 endModelList，避免“刚加上就 End”。
                        if (!active) {
                            return;
                        }
                        active = false;
                        onEnd();
                    }

                    @Override
                    protected void onBegin() {
                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }
                            if (t.getBuffManager() == null) {
                                continue;
                            }

                            GameUnit startSkillUnitForTarget = (this.startSkillUnit != null) ? this.startSkillUnit : t;
                            t.getBuffManager().addBuff(config, caster, startTime, startSkillUnitForTarget, sourceSkill);
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        // Buff 生命周期由 BuffManager 接管，这里立即结束即可。
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

            case RANGE:
                // 范围/场域：统一由 RangeEffect 扫描目标并触发 intervalNextEffectIds（最小闭环）。
                return new com.gzc.just.play.last.war.sceneserver.effect.RangeEffect(config, caster, targets,
                    currentTime);

            case FLY:
                // 投射物/飞行：按 projectileSpeed 计算命中时刻，到点后触发 hitNextEffectIds（最小闭环）。
                return new com.gzc.just.play.last.war.sceneserver.effect.FlyEffect(config, caster, targets,
                    currentTime);

            case LEADING:
                // 引导：持续 duration，成功结束触发 endNextEffectIds；被控/死亡等中断则 forceStop，不触发链。
                return new com.gzc.just.play.last.war.sceneserver.effect.LeadingEffect(config, caster, targets,
                    currentTime);

            case LINK:
                // 连线：距离/可打断/持续时间，结束时按 Break/Finish 分别触发两套 nextList。
                return new com.gzc.just.play.last.war.sceneserver.effect.LinkEffect(config, caster, targets,
                    currentTime);

            case SWITCH:
                // 开关类效果：挂载/卸载被动技能（最小闭环版本）
                return new com.gzc.just.play.last.war.sceneserver.effect.SwitchEffect(config, caster, targets,
                    currentTime);

            case PURIFY:
                // Purify/净化：对齐 C++ `CSSSkillEffect_Purification`,
                // 按 PurificationCfg 的 ePurType/lPurParameters/n32MaxNum 驱散。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        BattleNotifyGateway notifyGateway = caster != null ? GameUnitService.getSession(caster) : null;
                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }
                            if (t.getBuffManager() == null) {
                                continue;
                            }

                            int removed = t.getBuffManager().purify(config, startTime);

                            if (removed > 0) {
                                if (notifyGateway != null) {
                                    notifyGateway.notifySkillModelPurification(caster.getObjectId(), t.getObjectId(),
                                        config.getEffectId());
                                }
                                if (LOGGER.isDebugEnabled()) {
                                    LOGGER.debug("PURIFY: caster={} target={} type={} removed={} effectId={} name={}",
                                        caster.getObjectId(), t.getObjectId(), config.getPurificationType(), removed,
                                        config.getEffectId(), config.getEffectName());
                                }
                            }
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

            case SUMMON:
                // Summon/召唤：在同一 battle 内创建 NPC 并注册到战斗世界。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        BattleIdentityAccess identity = GameUnitService.getSession(caster);
                        BattleEffectChainAccess effectChain = GameUnitService.getSession(caster);
                        BattleUnitSpaceLookup space = GameUnitService.getSession(caster);
                        BattleOutboundGateway outbound = GameUnitService.getSession(caster);
                        BattleNotifyGateway notifyGateway = GameUnitService.getSession(caster);
                        if (identity == null) {
                            LOGGER.warn("SUMMON skipped (no session): caster={} effectId={} name={}",
                                caster.getObjectId(), config.getEffectId(), config.getEffectName());
                            return;
                        }

                        int lifeTimeMs = Math.max(0, config.getDuration());

                        java.util.List<Integer> npcTypeIds = (config.getSummonNpcTypeIds() != null)
                            ? config.getSummonNpcTypeIds()
                            : java.util.Collections.emptyList();
                        java.util.List<Integer> npcNums = (config.getSummonNums() != null)
                            ? config.getSummonNums()
                            : java.util.Collections.emptyList();

                        // 兼容旧映射：若未解析到结构化数组，则回退 baseValue/maxTargets。
                        if (npcTypeIds.isEmpty() || npcNums.isEmpty()) {
                            npcTypeIds =
                                java.util.Collections.singletonList(Math.max(1, Math.round(config.getBaseValue())));
                            npcNums = java.util.Collections.singletonList(Math.max(1, config.getMaxTargets()));
                        }

                        Position masterPos = GameObjectService.getPosition(caster);
                        Vector3 dirSnap = (this.chainDir != null) ? this.chainDir
                            : GameObjectService.getDirection(caster);

                        Position tarPos = masterPos;
                        int wayType = config.getSummonWayType();
                        if (wayType == 1) {
                            // DistDir：施法距离 + 朝向（对齐 C++ eSummonType_DistDir）
                            int distCfg = config.getSummonDistance();
                            if (masterPos != null && dirSnap != null && distCfg != 0) {
                                Vector3 nd = new Vector3(dirSnap.x, dirSnap.y, dirSnap.z);
                                Vector3Service.normalize(nd);
                                tarPos = new Position(
                                    masterPos.getX() + nd.getX() * distCfg,
                                    masterPos.getY(),
                                    masterPos.getZ() + nd.getZ() * distCfg);
                            }
                        } else if (wayType == 2) {
                            // Tarpos：目标位置（对齐 C++ eSummonType_Tarpos）
                            if (this.chainPos != null) {
                                tarPos = new Position(this.chainPos.getX(), this.chainPos.getY(), this.chainPos.getZ());
                            }
                        }

                        Vector3 cdir = GameObjectService.getDirection(caster);

                        int spawnIndex = 0;
                        for (int i = 0; i < npcTypeIds.size() && i < npcNums.size(); i++) {
                            Integer idObj = npcTypeIds.get(i);
                            Integer numObj = npcNums.get(i);

                            int npcTypeId = (idObj != null) ? idObj : 0;
                            int num = (numObj != null) ? numObj : 0;
                            if (npcTypeId <= 0 || num <= 0) {
                                continue;
                            }

                            for (int j = 0; j < num; j++) {
                                long objGuid = identity.nextSummonObjGuid();
                                if (objGuid <= 0) {
                                    continue;
                                }

                                NPC npc = effectChain.getUnitFactory().createNpc(
                                    objGuid,
                                    npcTypeId,
                                    (config.getEffectName() != null ? config.getEffectName() : "Summon") + "_"
                                        + npcTypeId,
                                    caster.getCamp(),
                                    200,
                                    0,
                                    20,
                                    5,
                                    4);

                                npc.setMasterGuid(caster.getObjectId());
                                if (cdir != null) {
                                    GameObjectService.setDirection(npc, cdir);
                                }

                                // 对齐 C++ ResetPos/GetAroundFreePos：召唤出生点要可落。
                                Position base = tarPos != null ? tarPos : masterPos;
                                double bx = base != null ? base.getX() : caster.getPosX();
                                double by = base != null ? base.getY() : caster.getPosY();
                                double bz = base != null ? base.getZ() : caster.getPosZ();

                                // 简单环形散开，避免重叠（距离单位同 GameUnit 的坐标系）。
                                double angle = identity.getRandom().nextDouble() * Math.PI * 2.0;
                                double dist = 0.8 + (spawnIndex * 0.35);
                                Position desired = new Position(
                                    bx + Math.cos(angle) * dist,
                                    by,
                                    bz + Math.sin(angle) * dist);

                                Position fixed = space.resetPos(desired, objGuid, true, true, 8);
                                GameObjectService.setPosition(npc, fixed != null ? fixed : desired);

                                // 对齐 C++ SetObjTotalLife
                                GameUnitService.setSummonTotalLife(npc, lifeTimeMs, startTime);

                                if (!space.registerUnit(npc)) {
                                    // 对齐 C++：召唤物创建失败时不再发 SummonEffect / SummonLife
                                    // （否则客户端会出现「有表现、世界内没有」的幽灵召唤物）
                                    LOGGER.warn("[SUMMON] register summon npc failed (duplicate objGuid): objGuid={}",
                                        objGuid);
                                    continue;
                                }

                                // 对齐 C++ SendSummonMsg：SummonEffect + SummonLife
                                // 直接调用 sendMsgToAllWatcher（对齐 C++ SendMsgToAllWatcher）
                                long casterGuid = caster.getObjectId();
                                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.SummonEffect summonMsg =
                                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.SummonEffect.newBuilder()
                                        .setMsgid(
                                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect)
                                        .setGuid(casterGuid)
                                        .setEffectid(config.getEffectId())
                                        .setNpcguid(objGuid)
                                        .build();
                                outbound.sendMsgToAllWatcher(casterGuid, summonMsg,
                                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE);

                                notifyGateway.notifySummonLifeTime(
                                    caster.getObjectId(),
                                    objGuid,
                                    lifeTimeMs,
                                    lifeTimeMs,
                                    GameObjectService.getPosition(npc),
                                    GameObjectService.getDirection(npc));

                                spawnIndex++;
                            }
                        }

                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

            case MOVE:
                // 对齐 C++ CSSSkillEffect_Move：
                // - HOME/Absolute/Opposite
                // - speed<=0 为瞬移
                // - FORCE 位移期间进入 Controlled，并通过 ForceMove 三件套协议同步
                return new SkillEffect(config, caster, targets, currentTime) {

                    private static final int MOVE_TYPE_HOME = 1;

                    private static final int MOVE_TYPE_ABSOLUTE = 2;

                    private static final int MOVE_TYPE_OPPOSITE = 3;

                    private static final int MOVED_TARGET_TARGET = 2;

                    private static final int MOVE_TO_HIT_ANGER = 0;

                    private static final int MOVE_TO_SELF = 1;

                    private static final int MOVE_TO_TARGET = 2;

                    private static final int MOVE_TO_TARGET_ANGER = 3;

                    private static final int MOVE_TO_MASTER_ANGER = 4;

                    private static final int MOVE_TO_SKILL_TARGET = 5;

                    private GameUnit movedUnit;

                    /** Absolute：移动到的目标点。 */
                    private Position absoluteTargetPos;

                    /** FORCE 位移方向（单位向量）。 */
                    private Vector3 forceDir;

                    /** FORCE 位移速度（单位/秒）。 */
                    private double forceSpeed;

                    private boolean interrupted;

                    @Override
                    protected void onBegin() {
                        try {
                            int effectId = config.getEffectId();
                            int moveType = config.getMoveType();

                            // 选择被移动者：Self / Target
                            movedUnit = caster;
                            if (config.getMovedTargetType() == MOVED_TARGET_TARGET) {
                                GameUnit t = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
                                if (t != null && !t.isDead() && isTargetAllowed(config, caster, t)) {
                                    movedUnit = t;
                                }
                            }

                            if (movedUnit == null || movedUnit.isDead()) {
                                suppressEndNextEffects = true;
                                return;
                            }
                            BattlePlayerIntentLookup intent = GameUnitService.getSession(movedUnit);
                            BattleUnitSpaceLookup space = GameUnitService.getSession(movedUnit);
                            BattleNotifyGateway notifyGateway = GameUnitService.getSession(movedUnit);
                            Position begin = GameObjectService.getPosition(movedUnit);
                            Position beginCopy =
                                begin != null ? new Position(begin.getX(), begin.getY(), begin.getZ()) : null;
                            Vector3 beginDir = GameObjectService.getDirection(movedUnit);

                            int speed = config.getMoveSpeed();
                            int distanceCfg = config.getMoveDistance();

                            // HOME：回城到出生点
                            if (moveType == MOVE_TYPE_HOME) {
                                if (space != null) {
                                    com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime rt =
                                        intent.getHeroRuntime(movedUnit.getObjectId());
                                    if (rt != null) {

                                        Position desired =
                                            new Position(rt.getBornX(), movedUnit.getPosY(), rt.getBornZ());
                                        Position finalPos = desired;
                                        if (space != null) {
                                            finalPos =
                                                space.resetPos(desired, movedUnit.getObjectId(), true, true, 8);
                                        }

                                        if (notifyGateway != null && effectId > 0 && beginCopy != null) {
                                            notifyGateway.notifySkillModelStartForceMoveTeleport(
                                                movedUnit.getObjectId(), effectId, beginCopy, beginDir, finalPos);
                                        }
                                        GameUnitService.getMovementAccess(movedUnit).teleportTo(movedUnit, finalPos);

                                        // HOME 为立即结束：对齐 C++，在 Begin 内触发“结束链”并抑制 end() 二次触发。
                                        triggerMoveEndChainInBegin(startTime);
                                        suppressEndNextEffects = true;
                                        return;
                                    }
                                }
                                // 没有出生点信息则直接结束（不触发后续）。
                                suppressEndNextEffects = true;
                                return;
                            }

                            // 计算 dir/targetPos
                            Vector3 dir = null;
                            Position targetPos = null;

                            if (moveType == MOVE_TYPE_ABSOLUTE) {
                                targetPos = computeAbsoluteTargetPos();
                                if (targetPos == null) {
                                    suppressEndNextEffects = true;
                                    return;
                                }

                                // 如果配置了最大距离限制，超出则不生效（对齐 C++ 的保护性判定）。
                                if (distanceCfg > 0 && beginCopy != null) {
                                    double dx = targetPos.getX() - beginCopy.getX();
                                    double dz = targetPos.getZ() - beginCopy.getZ();
                                    double d = Math.sqrt(dx * dx + dz * dz);
                                    if (d > distanceCfg) {
                                        suppressEndNextEffects = true;
                                        return;
                                    }
                                }

                                dir = computeDirTo(targetPos);
                                absoluteTargetPos = targetPos;

                            } else if (moveType == MOVE_TYPE_OPPOSITE) {
                                dir = computeOppositeDir();
                                if (dir == null) {
                                    suppressEndNextEffects = true;
                                    return;
                                }
                                // 目标点=当前位置+dir*distance
                                Position cur = GameObjectService.getPosition(movedUnit);
                                double cx = cur != null ? cur.getX() : movedUnit.getPosX();
                                double cy = cur != null ? cur.getY() : movedUnit.getPosY();
                                double cz = cur != null ? cur.getZ() : movedUnit.getPosZ();
                                double dist = Math.max(0, distanceCfg);
                                targetPos = new Position(cx + dir.getX() * dist, cy, cz + dir.getZ() * dist);
                            } else {
                                // 未知 moveType：直接结束
                                suppressEndNextEffects = true;
                                return;
                            }

                            if (dir == null) {
                                suppressEndNextEffects = true;
                                return;
                            }

                            // speed<=0：瞬移
                            if (speed <= 0) {
                                Position finalPos = targetPos;

                                if (space != null) {
                                    finalPos = resolveInstantMoveLanding(space, targetPos);
                                    if (effectId > 0 && beginCopy != null) {
                                        notifyGateway.notifySkillModelStartForceMoveTeleport(movedUnit.getObjectId(),
                                            effectId, beginCopy, beginDir, finalPos);
                                    }
                                }

                                GameUnitService.getMovementAccess(movedUnit).teleportTo(movedUnit, finalPos);

                                triggerMoveEndChainInBegin(startTime);
                                suppressEndNextEffects = true;
                                return;
                            }

                            // speed>0：强制位移
                            forceSpeed = Math.max(0.0, speed);
                            forceDir = Vector3Service.normalized(dir);

                            long durationMs;
                            if (moveType == MOVE_TYPE_OPPOSITE) {
                                // Opposite：按 distance/speed 算持续时间
                                durationMs = (long) Math.max(1, (Math.max(0, distanceCfg) * 1000.0) / forceSpeed);
                            } else {
                                // Absolute：按当前到目标点距离估算持续时间
                                double d = 0.0;
                                if (absoluteTargetPos != null) {
                                    double dx = absoluteTargetPos.getX() - movedUnit.getPosX();
                                    double dz = absoluteTargetPos.getZ() - movedUnit.getPosZ();
                                    d = Math.sqrt(dx * dx + dz * dz);
                                }
                                durationMs = (long) Math.max(1, (d * 1000.0) / forceSpeed);
                            }

                            boolean ifImpact = (moveType == MOVE_TYPE_OPPOSITE);

                            boolean started =
                                GameUnitService.getMovementAccess(movedUnit)
                                    .tryStartForceMove(movedUnit, effectId, forceDir,
                                        forceSpeed, durationMs, ifImpact, this);
                            if (!started) {
                                // 起步即遇阻：视为中断，不触发结束链。
                                interrupted = true;
                                suppressEndNextEffects = true;
                                return;
                            }

                            if (notifyGateway != null && effectId > 0 && beginCopy != null) {
                                notifyGateway.notifySkillModelStartForceMove(movedUnit.getObjectId(),
                                    effectId, beginCopy, forceDir, speed);
                            }

                        } catch (Exception e) {
                            LOGGER.error("MOVE effect begin failed: effectId={}, effectName={}, caster={} moved={}",
                                config.getEffectId(), config.getEffectName(), caster.getObjectId(),
                                movedUnit != null ? movedUnit.getObjectId() : 0, e);
                            suppressEndNextEffects = true;
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        if (movedUnit == null || movedUnit.isDead()) {
                            suppressEndNextEffects = true;
                            return true;
                        }

                        // 中断：不触发结束链
                        if (interrupted) {
                            suppressEndNextEffects = true;
                            return true;
                        }

                        // Absolute：到达/过冲即结束，并强行对齐到目标点
                        if (config.getMoveType() == MOVE_TYPE_ABSOLUTE && absoluteTargetPos != null) {
                            if (GameUnitService.isMoving(movedUnit)) {
                                double dx = absoluteTargetPos.getX() - movedUnit.getPosX();
                                double dz = absoluteTargetPos.getZ() - movedUnit.getPosZ();

                                double dist = Math.sqrt(dx * dx + dz * dz);
                                double canMoveDist = Math.max(0.0, forceSpeed) * (tickSpan / 1000.0);

                                double dot = 0.0;
                                if (forceDir != null) {
                                    dot = dx * forceDir.getX() + dz * forceDir.getZ();
                                }

                                // 对齐 C++：dist <= canMoveDist/2 或发生过冲（dot<=0）则认为到达
                                if ((canMoveDist > 0 && dist <= canMoveDist * 0.5) || dot <= 0.0) {
                                    BattleUnitSpaceLookup space = GameUnitService.getSession(movedUnit);
                                    Position finalPos = absoluteTargetPos;
                                    if (space != null) {
                                        finalPos =
                                            space.resetPos(absoluteTargetPos, movedUnit.getObjectId(), true, true, 8);
                                    }

                                    movedUnit.setPosX(finalPos.getX());
                                    movedUnit.setPosY(finalPos.getY());
                                    movedUnit.setPosZ(finalPos.getZ());

                                    GameUnitService.getMovementAccess(movedUnit).stopMove(movedUnit, true);
                                    return true;
                                }
                            }
                        }

                        // 对齐 C++：若 FORCE 位移已停止（时间到/外部停止），则结束效果。
                        if (!GameUnitService.isMoving(movedUnit)) {
                            // 如果不是我们主动 stop(true) 导致的停止，则视为中断
                            if (config.getMoveType() == MOVE_TYPE_ABSOLUTE
                                || config.getMoveType() == MOVE_TYPE_OPPOSITE) {
                                // MoveHolder 回调会标记 interrupted；这里兜底一次。
                                //（例如某些路径上 stopMove 先清理了 holder，再触发本 effect update）
                                // 不做额外处理。
                            }
                            return true;
                        }

                        return false;
                    }

                    @Override
                    protected void onEnd() {
                        // 若效果生命周期结束但目标仍在 FORCE 位移中，视为被打断。
                        if (movedUnit != null && GameUnitService.isMoving(movedUnit)) {
                            GameUnitService.getMovementAccess(movedUnit).stopMove(movedUnit, false);
                        }
                    }

                    @Override
                    public void onForceMoveStopped(GameUnit unit, int effectId, boolean finished) {
                        if (unit == null || movedUnit == null) {
                            return;
                        }
                        if (unit.getObjectId() != movedUnit.getObjectId()) {
                            return;
                        }
                        if (!finished) {
                            interrupted = true;
                        }
                    }

                    private Position resolveInstantMoveLanding(BattleUnitSpaceLookup space, Position targetPos) {
                        if (space == null || targetPos == null) {
                            return targetPos;
                        }
                        Position currentPos = GameObjectService.getPosition(movedUnit);
                        if (currentPos == null) {
                            currentPos = new Position(movedUnit.getPosX(), movedUnit.getPosY(), movedUnit.getPosZ());
                        }
                        if (config.getMoveType() == MOVE_TYPE_ABSOLUTE || config.getMoveType() == MOVE_TYPE_OPPOSITE) {
                            Position byPath = space.getFirstFreePosByPath(targetPos,
                                currentPos,
                                movedUnit.getObjectId(),
                                true,
                                true);
                            if (byPath != null) {
                                return byPath;
                            }
                        }
                        return space.resetPos(targetPos, movedUnit.getObjectId(), true, true, 8);
                    }

                    private Vector3 computeDirTo(Position pos) {
                        if (pos == null) {
                            return null;
                        }
                        double dx = pos.getX() - movedUnit.getPosX();
                        double dz = pos.getZ() - movedUnit.getPosZ();
                        double d2 = dx * dx + dz * dz;
                        if (d2 <= 1e-12) {
                            return new Vector3(1, 0, 0);
                        }
                        double d = Math.sqrt(d2);
                        return new Vector3(dx / d, 0, dz / d);
                    }

                    private Position computeAbsoluteTargetPos() {
                        int t = config.getMoveToTargetType();
                        if (t == MOVE_TO_SELF) {
                            return GameObjectService.getPosition(caster);
                        }
                        if (t == MOVE_TO_TARGET) {
                            GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
                            return tar != null ? GameObjectService.getPosition(tar) : null;
                        }
                        if (t == MOVE_TO_SKILL_TARGET) {
                            // Java 当前没有显式的“技能点选坐标”，先用 startSkillUnit/targets 兜底。
                            if (startSkillUnit != null) {
                                return GameObjectService.getPosition(startSkillUnit);
                            }
                            GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
                            return tar != null ? GameObjectService.getPosition(tar) : null;
                        }
                        // 兜底：用目标点
                        GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
                        return tar != null ? GameObjectService.getPosition(tar) : null;
                    }

                    private Vector3 computeOppositeDir() {
                        int t = config.getMoveToTargetType();
                        Vector3 base;

                        if (t == MOVE_TO_TARGET_ANGER) {
                            base = GameObjectService.getDirection(movedUnit);
                        } else if (t == MOVE_TO_MASTER_ANGER) {
                            base = GameObjectService.getDirection(caster);
                        } else if (t == MOVE_TO_HIT_ANGER) {
                            // 对齐 C++ Hit_Anger：尽量用“施法者->受击者”方向作为击退方向。
                            Position cp = GameObjectService.getPosition(caster);
                            Position mp = GameObjectService.getPosition(movedUnit);
                            if (cp != null && mp != null) {
                                double dx = mp.getX() - cp.getX();
                                double dz = mp.getZ() - cp.getZ();
                                double d2 = dx * dx + dz * dz;
                                if (d2 > 1e-12) {
                                    double d = Math.sqrt(d2);
                                    base = new Vector3(dx / d, 0, dz / d);
                                } else {
                                    base = GameObjectService.getDirection(movedUnit);
                                }
                            } else {
                                base = GameObjectService.getDirection(movedUnit);
                            }
                        } else if (t == MOVE_TO_SELF) {
                            base = GameObjectService.getDirection(movedUnit);
                        } else {
                            base = GameObjectService.getDirection(movedUnit);
                        }

                        if (base == null) {
                            base = new Vector3(1, 0, 0);
                        }
                        Vector3 b = new Vector3(base.getX(), 0, base.getZ());
                        Vector3Service.normalize(b);

                        int ang = config.getMoveAngleDeg();
                        double rad = Math.toRadians(ang);
                        double cos = Math.cos(rad);
                        double sin = Math.sin(rad);
                        double x = b.getX() * cos - b.getZ() * sin;
                        double z = b.getX() * sin + b.getZ() * cos;
                        Vector3 out = new Vector3(x, 0, z);
                        Vector3Service.normalize(out);
                        return out;
                    }

                    private void triggerMoveEndChainInBegin(long nowMillis) {
                        // MoveCfg 的 asSkillModelList 语义对应“结束链”，这里在 Begin 内显式触发并抑制 end() 重复触发。
                        if (config != null && config.getEndNextEffects() != null
                            && !config.getEndNextEffects().isEmpty()) {
                            triggerNextEffectCfgs(config.getEndNextEffects(), targets, nowMillis, startSkillUnit);
                        } else {
                            triggerNextEffects(config != null ? config.getEndNextEffectIds() : null, targets, nowMillis,
                                startSkillUnit);
                        }
                    }
                };

            case TELEPORT:
                // 对齐 C++ CSSSkillEffect_Move 的“瞬移/回城”等分支的最小闭环：
                // - SELF：按当前朝向前移 baseValue（或 range）距离
                // - 非 SELF：将目标瞬移到施法者当前位置（可用于拉拽/牵引的最小验证）
                return new SkillEffect(config, caster, targets, currentTime) {

                    @Override
                    protected void onBegin() {
                        try {
                            float rawDistance = config.getBaseValue();
                            if (rawDistance == 0) {
                                rawDistance = config.getRange();
                            }

                            float distance = Math.abs(rawDistance);
                            if (distance < 0) {
                                distance = 0;
                            }

                            long durationMs = Math.max(0, (long) config.getDuration());
                            // duration>0：视为“强制位移”（对齐 C++ MoveEffect 的 n32Speed>0 分支），复用 GameUnit.startForceMove。
                            if (durationMs > 0 && distance > 0) {
                                double speed = distance / (durationMs / 1000.0);
                                if (speed <= 0) {
                                    speed = 0.01;
                                }

                                if (config.getTargetType() == EffectConfig.TargetType.SELF) {
                                    Vector3 d = GameObjectService.getDirection(caster);
                                    if (d == null) {
                                        d = new Vector3(1, 0, 0);
                                    }
                                    Vector3Service.normalize(d);
                                    BattleNotifyGateway s = GameUnitService.getSession(caster);
                                    boolean started =
                                        GameUnitService.getMovementAccess(caster).tryStartForceMove(caster,
                                            config.getEffectId(), d, speed,
                                            durationMs, true, null);
                                    if (started && s != null) {
                                        s.notifySkillModelStartForceMove(caster.getObjectId(), config.getEffectId(),
                                            GameObjectService.getPosition(caster), d, (int) Math.round(speed));
                                    }

                                } else {
                                    Position casterPos = GameObjectService.getPosition(caster);
                                    boolean pushAway = rawDistance < 0;
                                    for (GameUnit target : targets) {
                                        if (target == null || target.isDead()) {
                                            continue;
                                        }

                                        Position tp = GameObjectService.getPosition(target);
                                        double dx =
                                            pushAway ? (tp.getX() - casterPos.getX()) : (casterPos.getX() - tp.getX());
                                        double dz =
                                            pushAway ? (tp.getZ() - casterPos.getZ()) : (casterPos.getZ() - tp.getZ());
                                        Vector3 d = new Vector3((float) dx, 0f, (float) dz);
                                        if (d.getX() == 0 && d.getZ() == 0) {
                                            d = new Vector3(1, 0, 0);
                                        }
                                        Vector3Service.normalize(d);
                                        BattleNotifyGateway s = GameUnitService.getSession(target);
                                        boolean started =
                                            GameUnitService.getMovementAccess(target).tryStartForceMove(target,
                                                config.getEffectId(), d, speed,
                                                durationMs, true, null);
                                        if (started && s != null) {
                                            s.notifySkillModelStartForceMove(target.getObjectId(), config.getEffectId(),
                                                GameObjectService.getPosition(target), d, (int) Math.round(speed));
                                        }

                                    }
                                }
                                return;
                            }

                            // duration<=0：瞬移
                            if (config.getTargetType() == EffectConfig.TargetType.SELF) {
                                Position dst = computeForwardDestination(caster, distance);
                                teleportUnit(caster, dst);
                            } else {
                                Position casterPos = GameObjectService.getPosition(caster);
                                Position dst = new Position(casterPos.getX(), casterPos.getY(), casterPos.getZ());
                                for (GameUnit target : targets) {
                                    if (target == null || target.isDead()) {
                                        continue;
                                    }
                                    teleportUnit(target, dst);
                                }
                            }

                        } catch (Exception e) {
                            LOGGER.error("TELEPORT effect failed: effectId={}, effectName={}, caster={}",
                                config.getEffectId(), config.getEffectName(), caster.getObjectId(), e);
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        // 瞬时效果：begin 即完成
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }

                    private void teleportUnit(GameUnit unit, Position dst) {
                        if (unit == null || dst == null) {
                            return;
                        }

                        Position finalPos = adjustTeleportDestination(unit, dst);

                        // 下行 Teleport 表现协议（对齐 C++ NotifyTeleportToGC）。
                        BattleNotifyGateway s = GameUnitService.getSession(unit);
                        if (s != null && config.getEffectId() > 0) {
                            Position begin = GameObjectService.getPosition(unit);
                            Position beginCopy =
                                begin != null ? new Position(begin.getX(), begin.getY(), begin.getZ()) : null;
                            Vector3 beginDir = GameObjectService.getDirection(unit);
                            s.notifySkillModelStartForceMoveTeleport(unit.getObjectId(), config.getEffectId(),
                                beginCopy, beginDir, finalPos);
                        }

                        GameUnitService.getMovementAccess(unit).teleportTo(unit, finalPos);

                    }

                    private Position adjustTeleportDestination(GameUnit unit, Position desired) {
                        // 优先使用 battle/session 的统一入口做落点修正（对齐 C++ GetAroundFreePos/ResetPos）。
                        BattleUnitSpaceLookup s = GameUnitService.getSession(unit);
                        if (s != null) {
                            // TELEPORT 不做动态阻挡修正（避免“瞬移到敌人身边”被推开），仅修正静态阻挡。
                            return s.resetPos(desired, unit.getObjectId(), true, false, 8);
                        }

                        // 兜底：无 battle/session 时只做静态格子检查。
                        GridNavMap navMap = GameUnitService.getNavMap(unit);
                        if (navMap == null) {
                            return desired;
                        }

                        int tx = navMap.toCellX(desired.getX());
                        int ty = navMap.toCellY(desired.getZ());
                        if (!navMap.isStaticBlocked(tx, ty)) {
                            return desired;
                        }

                        // 小半径 ring 搜索最近可落点
                        int maxRadius = 8;
                        double bestD2 = Double.MAX_VALUE;
                        int bestX = -1;
                        int bestY = -1;

                        for (int r = 1; r <= maxRadius; r++) {
                            boolean foundInRing = false;
                            for (int dx = -r; dx <= r; dx++) {
                                for (int dy = -r; dy <= r; dy++) {
                                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                                        continue;
                                    }
                                    int cx = tx + dx;
                                    int cy = ty + dy;
                                    if (navMap.isStaticBlocked(cx, cy)) {
                                        continue;
                                    }
                                    foundInRing = true;
                                    double wx = navMap.cellCenterX(cx);
                                    double wz = navMap.cellCenterZ(cy);
                                    double ddx = wx - desired.getX();
                                    double ddz = wz - desired.getZ();
                                    double d2 = ddx * ddx + ddz * ddz;
                                    if (d2 < bestD2) {
                                        bestD2 = d2;
                                        bestX = cx;
                                        bestY = cy;
                                    }
                                }
                            }
                            if (foundInRing && bestX >= 0) {
                                break;
                            }
                        }

                        if (bestX >= 0) {
                            return new Position(navMap.cellCenterX(bestX), desired.getY(), navMap.cellCenterZ(bestY));
                        }
                        return desired;
                    }

                    private Position computeForwardDestination(GameUnit unit, float distance) {
                        Position cur = GameObjectService.getPosition(unit);
                        if (distance <= 0) {
                            return cur;
                        }

                        Vector3 dir = GameObjectService.getDirection(unit);
                        if (dir == null) {
                            dir = new Vector3(1, 0, 0);
                        }
                        double dx = dir.getX();
                        double dz = dir.getZ();
                        double len = Math.sqrt(dx * dx + dz * dz);
                        if (len < 1e-6) {
                            dx = 1;
                            dz = 0;
                            len = 1;
                        }

                        double nx = dx / len;
                        double nz = dz / len;

                        return new Position(cur.getX() + nx * distance, cur.getY(), cur.getZ() + nz * distance);
                    }
                };

            case SHIELD:
                // 护盾：吸收伤害（对齐 C++ 吸收/护盾类语义的最小闭环：先扣护盾，再扣血）。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        long durationMs = Math.max(0L, (long) config.getDuration());
                        boolean stackable = config.isStackable();

                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }

                            int shield = computeShieldAmount(config, caster, t);
                            if (shield <= 0) {
                                continue;
                            }

                            GameUnitService.getCombatAccess(t).applyShield(t, shield, startTime, durationMs, stackable);

                            if (LOGGER.isDebugEnabled()) {
                                LOGGER.debug(
                                    "SHIELD applied: caster={} target={} shield={} durationMs={} stackable={} effectId={} name={}",
                                    caster.getObjectId(), t.getObjectId(), shield, durationMs, stackable,
                                    config.getEffectId(), config.getEffectName());
                            }
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        // 护盾生命周期由 GameUnit 自己维护（到期/被打破）。
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

            default:
                LOGGER.warn("Unknown effect type: {}", config.getEffectType());
                return null;
        }
    }

    private boolean isTargetAllowed(EffectConfig cfg, GameUnit caster, GameUnit target) {
        return cfg != null && cfg.isTargetAllowed(caster, target);
    }

    private int computeShieldAmount(EffectConfig cfg, GameUnit caster, GameUnit target) {
        if (cfg == null || target == null) {
            return 0;
        }

        float base = cfg.getBaseValue();

        // 百分比护盾：baseValue 既支持 [0,1] 比例，也支持 [0,100] 百分比。
        if (cfg.isPercentage()) {
            double pct = base;
            double ratio = (pct <= 1.0) ? pct : (pct / 100.0);
            return Math.max(0, (int) Math.round(target.getMaxHealth() * ratio));
        }

        // 非百分比：允许按 caster 属性做加法/乘法加成（复用 AttributeCalculator 的 modifier 语义）。
        GameUnit unitForAttr = caster != null ? caster : target;
        float v = AttributeCalculator.calculateFinalAttribute(
            base,
            toAttributeModifiers(cfg.getAdditiveModifiers()),
            toAttributeModifiers(cfg.getMultiplicativeModifiers()),
            unitForAttr);
        return Math.max(0, Math.round(v));
    }

    private List<AttributeCalculator.AttributeModifier> toAttributeModifiers(
        List<EffectConfig.AttributeModifier> source) {
        if (source == null || source.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<AttributeCalculator.AttributeModifier> list = new ArrayList<>(source.size());
        for (EffectConfig.AttributeModifier m : source) {
            if (m == null) {
                continue;
            }
            list.add(new AttributeCalculator.AttributeModifier(m.getAttributeType(), m.getCoefficient()));
        }
        return list;
    }

}
