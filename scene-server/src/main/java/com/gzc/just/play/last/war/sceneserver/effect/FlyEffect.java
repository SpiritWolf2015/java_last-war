package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

import java.util.Collections;
import java.util.List;

/**
 * 投射物/飞行效果（对齐 C++ `CSSSkillEffect_Fly` 的最小闭环）。
 * <p>
 * 当前实现：
 * - Begin：选择一个目标，按距离与 projectileSpeed 计算命中时刻
 * - Update：到点后触发 hitNextEffectIds，并结束
 * <p>
 * 说明：穿透/回旋/弹跳/多投射物等复杂语义后续再补齐。
 */
public class FlyEffect extends SkillEffect {

    private transient BattleSession session;
    private transient GameUnit hitTarget;

    private long hitAtMillis;
    private boolean hitTriggered;

    public FlyEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.hitAtMillis = startTime;
        this.hitTriggered = false;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active && !hitTriggered) {
            this.hitAtMillis = newStartTime;
        }
    }

    @Override
    protected void onBegin() {
        if (caster == null || config == null) {
            return;
        }

        this.session = BattleSession.getSessionByUnitId(caster.getObjectId());

        this.hitTarget = selectHitTarget();
        if (this.hitTarget == null) {
            // 无目标：立即结束
            this.hitTriggered = true;
            return;
        }

        long delayMs = computeTravelDelayMillis(caster, hitTarget);
        this.hitAtMillis = startTime + Math.max(0L, delayMs);

        // 0ms：视为瞬时命中
        if (this.hitAtMillis <= startTime) {
            triggerHit(startTime);
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (hitTriggered) {
            return true;
        }

        // 若目标已死亡/不可用，视为“命中失败”直接结束（最小闭环）
        if (hitTarget == null || hitTarget.isDead()) {
            hitTriggered = true;
            return true;
        }

        if (currentTime < hitAtMillis) {
            return false;
        }

        triggerHit(currentTime);
        return true;
    }

    @Override
    protected void onEnd() {
        // no-op
    }

    private void triggerHit(long nowMillis) {
        if (hitTriggered) {
            return;
        }
        hitTriggered = true;

        if (session == null || caster == null || hitTarget == null || config == null) {
            return;
        }

        List<Integer> nextIds = config.getHitNextEffectIds();
        if (nextIds == null || nextIds.isEmpty()) {
            return;
        }

        session.addEffectsFromCfg(nextIds, caster, Collections.singletonList(hitTarget), nowMillis);
    }

    private GameUnit selectHitTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!isTargetAllowed(t)) {
                continue;
            }
            return t;
        }
        return null;
    }

    private long computeTravelDelayMillis(GameUnit from, GameUnit to) {
        float speed = config != null ? config.getProjectileSpeed() : 0f;
        if (speed <= 0f) {
            return 0L;
        }

        Position fp = from != null ? from.getPosition() : null;
        Position tp = to != null ? to.getPosition() : null;
        if (fp == null || tp == null) {
            return 0L;
        }

        double dx = tp.getX() - fp.getX();
        double dz = tp.getZ() - fp.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);

        // 如果配置了 range，超出则不命中（直接返回一个很大的 delay，让外部提前结束）
        float maxRange = Math.max(0f, config.getRange());
        if (maxRange > 0 && dist > maxRange) {
            return Long.MAX_VALUE / 4;
        }

        double seconds = dist / speed;
        if (seconds <= 0) {
            return 0L;
        }
        return (long) Math.ceil(seconds * 1000.0);
    }

    private boolean isTargetAllowed(GameUnit target) {
        if (caster == null || target == null || config == null) {
            return false;
        }
        switch (config.getTargetType()) {
            case ENEMY:
                return caster.isEnemy(target);
            case ALLY:
                return caster.isAlly(target);
            case SELF:
                return caster == target;
            case ALL:
                return true;
            default:
                return false;
        }
    }
}
