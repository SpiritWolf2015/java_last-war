package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** ShieldSkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class ShieldSkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private static final Logger LOGGER = LoggerFactory.getLogger(ShieldSkillEffect.class);

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    public ShieldSkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        super(config, caster, targets, currentTime);
        this.owner = owner;
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.currentTime = currentTime;
    }

    @Override
    protected void onBegin() {
        long durationMs = Math.max(0L, (long) config.getDuration());
        boolean stackable = config.isStackable();

        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!owner.isTargetAllowed(config, caster, t)) {
                continue;
            }

            int shield = owner.computeShieldAmount(config, caster, t);
            if (shield <= 0) {
                continue;
            }

            gameUnitQueryService.getCombatAccess(t).applyShield(t, shield, startTime, durationMs, stackable);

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
}
