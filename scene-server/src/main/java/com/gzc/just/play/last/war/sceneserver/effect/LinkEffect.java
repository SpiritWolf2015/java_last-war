package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

import java.util.Collections;
import java.util.List;

/**
 * 连线效果（对齐 C++ `CSSSkillEffect_Link` 的最小闭环）。
 * <p>
 * 语义：
 * - Begin：记录起点，进入 Link 状态
 * - Update：
 *   - 可打断：施法者死亡/被控（眩晕/沉默）时断开
 *   - 距离：超过最远距离（使用 cfg.range）断开
 *   - 持续：到达持续时间（使用 cfg.duration）视为完成
 * - End：
 *   - Break：触发 cfg.linkBreakNextEffectIds
 *   - Finish：触发 cfg.linkFinishNextEffectIds
 */
public class LinkEffect extends SkillEffect {

    private enum LinkState {
        BEGIN,
        FINISH,
        BREAK
    }

    private transient BattleSession session;
    private transient GameUnit linkTarget;
    private transient Position beginPos;
    private LinkState state = LinkState.BEGIN;

    public LinkEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }

    @Override
    protected void onBegin() {
        if (caster == null || config == null) {
            state = LinkState.BREAK;
            return;
        }
        this.session = BattleSession.getSessionByUnitId(caster.getObjectId());
        this.beginPos = caster.getPosition();
        this.state = LinkState.BEGIN;

        this.linkTarget = selectTarget();
        if (this.linkTarget == null) {
            state = LinkState.BREAK;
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

        // 可打断：眩晕/沉默/沉默标记等
        if (config.isLinkCanBeBreak() && (caster.isStunned() || caster.isSilenced() || caster.isSilent())) {
            state = LinkState.BREAK;
            return true;
        }

        // 距离检查：cfg.range 作为 farthestDistance
        float farthest = Math.max(0f, config.getRange());
        if (farthest > 0f) {
            Position from = config.isLinkUseCasterPosAsStartPoint() ? caster.getPosition() : beginPos;
            if (from == null) {
                from = beginPos;
            }
            Position to = linkTarget.getPosition();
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
        if (session == null || caster == null || linkTarget == null || config == null) {
            return;
        }

        if (state == LinkState.BREAK) {
            List<Integer> ids = config.getLinkBreakNextEffectIds();
            if (ids != null && !ids.isEmpty()) {
                session.addEffectsFromCfg(ids, caster, Collections.singletonList(linkTarget), lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime, linkTarget, sourceSkill);
            }
        } else if (state == LinkState.FINISH) {
            List<Integer> ids = config.getLinkFinishNextEffectIds();
            if (ids != null && !ids.isEmpty()) {
                session.addEffectsFromCfg(ids, caster, Collections.singletonList(linkTarget), lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime, linkTarget, sourceSkill);
            }
        }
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
