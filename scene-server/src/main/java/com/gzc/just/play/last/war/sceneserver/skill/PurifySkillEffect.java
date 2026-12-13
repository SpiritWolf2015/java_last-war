package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** PurifySkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class PurifySkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private static final Logger LOGGER = LoggerFactory.getLogger(PurifySkillEffect.class);

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    public PurifySkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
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
        BattleNotifyGateway notifyGateway = caster != null ? gameUnitQueryService.getNotifyGateway(caster) : null;
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!owner.isTargetAllowed(config, caster, t)) {
                continue;
            }
            if (gameUnitQueryService.getBuffManager(t) == null) {
                continue;
            }

            int removed = gameUnitQueryService.getBuffManager(t).purify(config, startTime);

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
}
