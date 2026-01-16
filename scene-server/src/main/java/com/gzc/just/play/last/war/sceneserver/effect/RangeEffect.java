package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 范围/场域效果（对齐 C++ `CSSSkillEffect_Range` 的最小闭环）。
 * <p>
 * 当前实现：
 * - Begin：锁定中心点（默认使用施法者当下位置）
 * - Update：按 intervalTime 跳频扫描 battle 内单位（圆形范围），命中目标后触发 intervalNextEffectIds
 * - End：可触发 endNextEffectIds（由基类 SkillEffect 统一处理）
 */
public class RangeEffect extends SkillEffect {

    private static final Logger log = LoggerFactory.getLogger(RangeEffect.class);

    private transient BattleSession session;

    private double centerX;
    private double centerZ;

    private long nextIntervalAt;

    public RangeEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.nextIntervalAt = startTime;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active) {
            this.nextIntervalAt = newStartTime;
        }
    }

    @Override
    protected void onBegin() {
        if (caster == null) {
            return;
        }
        this.session = BattleSession.getSessionByUnitId(caster.getObjectId());

        Position p = caster.getPosition();
        if (p != null) {
            this.centerX = p.getX();
            this.centerZ = p.getZ();
        }

        // 立即触发一次（对齐 C++：range 可以在 begin 即生效）
        tryTriggerInterval(startTime);
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (config == null) {
            return true;
        }

        long durationMs = Math.max(0L, (long) config.getDuration());
        if (durationMs > 0 && currentTime - startTime >= durationMs) {
            return true;
        }

        long intervalMs = Math.max(0L, (long) config.getIntervalTime());
        if (intervalMs <= 0) {
            // 没有 interval：认为一次性场域（begin 已触发过一次）
            return true;
        }

        if (currentTime < nextIntervalAt) {
            return false;
        }

        nextIntervalAt = currentTime + intervalMs;
        tryTriggerInterval(currentTime);
        return false;
    }

    @Override
    protected void onEnd() {
        // no-op（end 链由 SkillEffect 基类统一触发）
    }

    private void tryTriggerInterval(long nowMillis) {
        if (session == null || caster == null || config == null) {
            return;
        }

        List<Integer> nextIds = config.getIntervalNextEffectIds();
        if (nextIds == null || nextIds.isEmpty()) {
            return;
        }

        float range = Math.max(0f, config.getRange());
        double r2 = (double) range * (double) range;

        List<GameUnit> selected = new ArrayList<>();
        for (GameUnit u : session.getAllUnits()) {
            if (u == null || u.isDead()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }

            Position up = u.getPosition();
            if (up == null) {
                continue;
            }
            double dx = up.getX() - centerX;
            double dz = up.getZ() - centerZ;
            if (dx * dx + dz * dz > r2) {
                continue;
            }

            selected.add(u);
            int maxTargets = Math.max(0, config.getMaxTargets());
            if (maxTargets > 0 && selected.size() >= maxTargets) {
                break;
            }
        }

        if (selected.isEmpty()) {
            return;
        }

        for (GameUnit t : selected) {
            try {
                session.addEffectsFromCfg(nextIds, caster, Collections.singletonList(t), nowMillis);
            } catch (Exception e) {
                log.debug("RANGE trigger next failed: battleId={} caster={} target={} effectId={}",
                        session.getBattleId(),
                        caster.getObjectId(),
                        t != null ? t.getObjectId() : 0,
                        config.getEffectId(),
                        e);
            }
        }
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
