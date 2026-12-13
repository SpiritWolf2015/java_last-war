package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.Collections;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 连线效果（对齐 C++ `CSSSkillEffect_Link` 的最小闭环）。
 * <p>
 * 语义：
 * - Begin：记录起点，广播 `NotifySkillModelStartLink`，进入 Link 状态
 * - Update：
 *   - 可打断：施法者死亡/被控（眩晕/沉默）时断开
 *   - 距离：超过最远距离（使用 cfg.range）断开
 *   - 持续：到达持续时间（使用 cfg.duration）视为完成
 * - End：
 *   - 广播 `NotifySkillModelStopLink`
 *   - Break：触发 cfg.linkBreakNextEffectIds
 *   - Finish：触发 cfg.linkFinishNextEffectIds
 */
public class LinkEffect extends SkillEffect implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameObjectService gameObjectService = new GameObjectService();

    private BattleNotifyGateway notifyGateway;

    private BattleEffectChainAccess effectChain;

    private GameUnit linkTarget;

    private Position beginPos;

    private LinkState state = LinkState.BEGIN;

    private long casterGuid;

    private int effectId;

    private int modelUniqueId;

    private boolean startNotified;

    public LinkEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }

    @Override
    protected void onBegin() {
        this.startNotified = false;

        if (caster == null || config == null) {
            state = LinkState.BREAK;
            return;
        }

        this.casterGuid = caster.getObjectId();
        this.effectId = config.getEffectId();
        this.modelUniqueId = calcModelUniqueId();
        this.notifyGateway = gameUnitQueryService.getNotifyGateway(caster);
        this.effectChain = gameUnitQueryService.getEffectChain(caster);
        this.beginPos = getChainPos() != null ? getChainPos() : gameObjectService.getPosition(caster);
        this.state = LinkState.BEGIN;

        this.linkTarget = selectTarget();
        if (this.linkTarget == null) {
            state = LinkState.BREAK;
            return;
        }

        if (notifyGateway != null && casterGuid > 0 && effectId > 0 && modelUniqueId > 0) {
            notifyGateway.notifySkillModelStartLink(casterGuid,
                beginPos,
                linkTarget.getObjectId(),
                effectId,
                modelUniqueId,
                config.isLinkUseCasterPosAsStartPoint());
            startNotified = true;
        }

    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null || config == null || linkTarget == null) {
            state = LinkState.BREAK;
            return true;
        }

        // 施法者/目标死亡：断开
        if (caster.isDead() || linkTarget.isDead()) {
            state = LinkState.BREAK;
            return true;
        }

        // C++ `CSSSkillEffect_Link::Update()` 的 break 门主要是 dead + (canBreak && Dizziness/Silence)。
        // Java 继续把 Reliving/UnderControl 放进来，作为来自 Skill/AI/ActionState 的安全前移兜底；
        // 沉默当前只认 `isSilenced()` 这条活跃主链，历史 silent 兼容位已物理删除。

        if (config.isLinkCanBeBreak()
            && (caster.isReliving() || gameUnitQueryService.isUnderControl(caster)
                || caster.isStunned() || caster.isSilenced())) {

            state = LinkState.BREAK;
            return true;
        }

        // 距离检查：cfg.range 作为 farthestDistance
        float farthest = Math.max(0f, config.getRange());
        if (farthest > 0f) {
            Position from = config.isLinkUseCasterPosAsStartPoint() ? gameObjectService.getPosition(caster) : beginPos;
            if (from == null) {
                from = beginPos;
            }
            Position to = gameObjectService.getPosition(linkTarget);
            if (from != null && to != null) {
                double dx = to.getX() - from.getX();
                double dz = to.getZ() - from.getZ();
                double d2 = dx * dx + dz * dz;
                double r2 = (double) farthest * (double) farthest;
                if (d2 > r2) {
                    state = LinkState.BREAK;
                    return true;
                }
            }
        }

        // 持续时间：cfg.duration 作为 lastTime（对齐 C++：lastTime<=0 视为立即完成）
        long lastMs = Math.max(0L, (long) config.getDuration());
        if (lastMs <= 0 || currentTime - startTime >= lastMs) {
            state = LinkState.FINISH;
            return true;
        }

        return false;
    }

    @Override
    protected void onEnd() {
        // stopLink：即使后续链无法触发，也要先把表现闭环
        if (startNotified && casterGuid > 0 && modelUniqueId > 0) {
            BattleNotifyGateway notifier = notifyGateway != null ? notifyGateway
                : (caster != null ? gameUnitQueryService.getNotifyGateway(caster) : null);
            if (notifier != null) {
                notifier.notifySkillModelStopLink(casterGuid, modelUniqueId);
            }
        }

        if (effectChain == null || caster == null || linkTarget == null || config == null) {
            return;
        }

        if (state == LinkState.BREAK) {
            if (config.getLinkBreakNextEffects() != null && !config.getLinkBreakNextEffects().isEmpty()) {
                effectChain.addEffectsFromNextCfgs(config.getLinkBreakNextEffects(), caster,
                    Collections.singletonList(linkTarget), lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime,
                    linkTarget, sourceSkill);
                return;
            }

            List<Integer> ids = config.getLinkBreakNextEffectIds();
            if (ids != null && !ids.isEmpty()) {
                effectChain.addEffectsFromCfg(ids, caster, Collections.singletonList(linkTarget),
                    lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime, linkTarget, sourceSkill);
            }

        } else if (state == LinkState.FINISH) {
            if (config.getLinkFinishNextEffects() != null && !config.getLinkFinishNextEffects().isEmpty()) {
                effectChain.addEffectsFromNextCfgs(config.getLinkFinishNextEffects(), caster,
                    Collections.singletonList(linkTarget), lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime,
                    linkTarget, sourceSkill);
                return;
            }

            List<Integer> ids = config.getLinkFinishNextEffectIds();
            if (ids != null && !ids.isEmpty()) {
                effectChain.addEffectsFromCfg(ids, caster, Collections.singletonList(linkTarget),
                    lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime, linkTarget, sourceSkill);
            }
        }

    }

    private int calcModelUniqueId() {
        int id = (int) (getUniqueId() & 0x7fffffffL);
        if (id <= 0) {
            id = (int) (System.nanoTime() & 0x7fffffffL);
        }
        return id;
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
