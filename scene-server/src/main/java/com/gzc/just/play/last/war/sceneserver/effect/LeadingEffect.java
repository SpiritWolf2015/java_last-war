package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 引导效果（对齐 C++ `CSSSkillEffect_Leading` 的最小闭环）。
 * <p>
 * 对齐点：
 * - Begin：记录引导结束时间（startTime + duration），并广播 `NotifySkillModelLeading(state=Begin)`
 * - Update：若施法者死亡/被控（眩晕/沉默）则失败中断；到期则成功结束
 * - End：广播最终状态；success 时由 {@link SkillEffect#end()} 统一触发 endNextEffects，同时停止依赖效果
 */
public class LeadingEffect extends SkillEffect implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private long endAtMillis;

    private BattleNotifyGateway notifyGateway;

    private BattlePlayerLookup playerLookup;

    private BattlePlayerIntentLookup intent;

    private BattleOutboundGateway outbound;

    private GameUnit leadingTarget;

    private int modelUniqueId;

    private boolean success;

    private boolean beginNotified;

    /**
     * 对齐 C++ `m_isUsingSkill`：Begin 设 TRUE，End 设 FALSE。
     * <p>
     * C++ 技能状态机 HeartBeat 通过轮询 `IsUsingSkill()` 驱动 USING→LASTING 转换；
     * Java 虽然靠 `usingDuration` 时间驱动，但 `isUsingSkillEffect()` 仍被
     * `Skill.canMoveWhileRunning()`、`Skill.tryCancelInternal()` 等路径消费，
     * 因此需要保持语义一致。
     */
    private boolean usingSkill = true;

    private long casterGuid;

    private final UnitCapabilityProvider capabilityProvider;

    private int effectId;

    private long leadingTargetGuid;

    public LeadingEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime,
        UnitCapabilityProvider capabilityProvider) {
        super(config, caster, targets, startTime);
        this.capabilityProvider = capabilityProvider;
        this.endAtMillis = startTime;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active) {
            long durationMs = config != null ? Math.max(0L, (long) config.getDuration()) : 0L;
            this.endAtMillis = newStartTime + durationMs;
        }
    }

    @Override
    protected void onBegin() {
        this.success = false;
        this.beginNotified = false;
        this.usingSkill = true;
        this.casterGuid = caster != null ? caster.getObjectId() : 0L;
        this.effectId = config != null ? config.getEffectId() : 0;

        long durationMs = config != null ? Math.max(0L, (long) config.getDuration()) : 0L;
        this.endAtMillis = startTime + durationMs;

        if (caster != null) {
            this.notifyGateway = gameUnitQueryService.getNotifyGateway(caster);
            this.playerLookup = gameUnitQueryService.getPlayerIntent(caster);
            this.intent = gameUnitQueryService.getPlayerIntent(caster);
            this.outbound = capabilityProvider.getOutbound(caster);
        }
        this.leadingTarget = selectTarget();
        this.leadingTargetGuid = leadingTarget != null ? leadingTarget.getObjectId() : 0L;

        this.modelUniqueId = calcModelUniqueId();

        if (notifyGateway != null && casterGuid > 0 && effectId > 0 && modelUniqueId > 0) {
            notifyGateway.notifySkillModelLeading(casterGuid, effectId, modelUniqueId, leadingTargetGuid,
                EffectConsts.STATE_BEGIN);
            beginNotified = true;
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null) {
            return true;
        }

        if (notifyGateway == null) {
            notifyGateway = gameUnitQueryService.getNotifyGateway(caster);
            playerLookup = gameUnitQueryService.getPlayerIntent(caster);
            intent = gameUnitQueryService.getPlayerIntent(caster);
            outbound = capabilityProvider.getOutbound(caster);
        }

        // ── 对齐 C++ Leading::Update 中断门 ──
        // C++ 中断时直接 return eEC_EffectEnd（走正常 End 路径），End() 无条件
        // StopDependedEffect()，仅 Success 时触发 AddEffectsFromCfg（endNext）。
        // Java 修复：移除 forceStop()，直接 return true 走正常 end() 路径，
        // 由 onEnd() 根据 !success 抑制 endNext。

        // C++ `CSSSkillEffect_Leading::Update()` 的局部 effect 门主要只看 Dizziness/Silence。
        // Java 这里继续保留 Reliving/UnderControl，作为来自 Skill/AI/ActionState 的安全前移；
        // 沉默当前只认 `isSilenced()` 这条活跃主链，历史 silent 兼容位已物理删除。

        if (caster.isDead() || caster.isReliving() || gameUnitQueryService.isUnderControl(caster)
            || caster.isStunned() || caster.isSilenced()) {

            success = false;
            return true;
        }

        if (config == null) {
            return true;
        }

        // 对齐 C++ bIsCheckTargetSta：检查目标状态与锁定目标变化
        if (config.isLeadingCheckTargetState()) {
            // C++ 不做惰性重选：target==NULL 直接中断
            if (leadingTarget == null || leadingTarget.isDead()) {
                success = false;
                return true;
            }

            // 英雄引导：锁定目标发生变化则断（对齐 C++ GetLockedTargetGUID 校验）
            if (gameUnitQueryService.isHero(caster) && notifyGateway != null) {
                Long playerGuid = playerLookup.resolvePlayerGuidByHeroObjGuid(caster.getObjectId());
                if (playerGuid != null && playerGuid > 0) {
                    Long locked = intent.getLockedTarget(playerGuid);
                    if (locked != null && locked > 0 && locked.longValue() != leadingTarget.getObjectId()) {
                        success = false;
                        return true;
                    }
                }
            }
        }

        // duration<=0：视为立即成功
        long durationMs = Math.max(0L, (long) config.getDuration());
        if (durationMs <= 0) {
            success = true;
            return true;
        }

        boolean done = currentTime >= endAtMillis;
        if (done) {
            success = true;
        }

        return done;
    }

    @Override
    protected void onEnd() {
        this.usingSkill = false;

        // 对齐 C++ Leading::End：仅 eLeading_Success 时 AddEffectsFromCfg（endNext 链）。
        // 失败时抑制 endNext，但 stopDependentEffects 已由 end() 无条件执行（!forceStop 路径）。
        if (!success) {
            this.suppressEndNextEffects = true;
        }

        if (!beginNotified || casterGuid <= 0 || effectId <= 0 || modelUniqueId <= 0 || notifyGateway == null) {
            return;
        }

        // 对齐 C++：构建 NotifySkillModelLeading 协议并调用 SendMsgToAllWatcher
        int state = success ? EffectConsts.STATE_END : EffectConsts.STATE_FAIL;
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifySkillModelLeading.Builder b =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifySkillModelLeading.newBuilder()
                .setMsgid(
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setUniqueid(modelUniqueId)
                .setState(state);
        if (leadingTargetGuid > 0) {
            b.setTarguid(leadingTargetGuid);
        }

        outbound.sendMsgToAllWatcher(casterGuid, b.build(),
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE);
    }

    @Override
    public boolean isUsingSkillEffect() {
        return usingSkill;
    }

    @Override
    public boolean canStopUsing() {
        // 对齐 C++ Leading.IsCanStopUsing：bIsCanBreak && !bIsCanMove
        return config != null && config.isEffectCanBreak() && !config.isEffectCanMove();
    }

    @Override
    public boolean canMoveWhileUsing() {
        // 对齐 C++ Leading.IfCanMove：bIsCanMove
        return config == null || config.isEffectCanMove();
    }

    private int calcModelUniqueId() {
        return (int) getUniqueId();
    }

    private GameUnit selectTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            return t;
        }
        return null;
    }
}
