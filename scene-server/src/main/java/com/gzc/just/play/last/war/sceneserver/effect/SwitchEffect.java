package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.SwitchRuntime;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 开关类效果（对齐 C++ SSSkillEffect_Switch）。
 * <p>
 * 语义：按“开/关”状态切换一组被动技能：
 * - 关闭 -> 开启：为施法者挂载被动技能
 * - 开启 -> 关闭：卸载之前挂载的被动技能
 *
 * <p>注意：该效果本身是“瞬时效果”，Begin 后立刻结束。</p>
 */
public class SwitchEffect extends SkillEffect implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private static final Logger LOGGER = LoggerFactory.getLogger(SwitchEffect.class);

    public SwitchEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }

    @Override
    protected void onBegin() {
        if (config == null || caster == null) {
            return;
        }

        if (sourceSkill != null) {
            sourceSkill.setCooldownAllowed(false);
        }

        List<Integer> passiveIds = config.getSwitchPassiveSkillIds();

        if (passiveIds == null || passiveIds.isEmpty()) {
            return;
        }
        BattleEffectChainAccess session = gameUnitQueryService.getEffectChain(caster);
        if (session == null) {
            return;
        }

        PassiveSkillManager mgr = session.getPassiveSkillManager();
        if (mgr == null) {
            return;
        }

        SwitchRuntime runtime =
            mgr.getOrCreateSwitchRuntime(caster.getObjectId(), config.getEffectId());
        if (runtime == null) {
            return;
        }

        long nowMillis = startTime > 0 ? startTime : System.currentTimeMillis();

        if (!runtime.open) {
            // 关闭 -> 开启
            runtime.open = true;
            runtime.passiveUniqueIds.clear();

            for (Integer pid : passiveIds) {
                if (pid == null || pid <= 0) {
                    continue;
                }
                long uid = mgr.addPassiveSkill(caster, pid, nowMillis);
                if (uid > 0) {
                    runtime.passiveUniqueIds.add(uid);
                }
            }

        } else {
            // 开启 -> 关闭
            runtime.open = false;

            for (Long uid : runtime.passiveUniqueIds) {
                if (uid != null && uid > 0) {
                    mgr.removePassiveSkill(uid);
                }
            }
            runtime.passiveUniqueIds.clear();
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("SWITCH toggle: caster={} effectId={} open={} passiveCnt={}",
                caster.getObjectId(),
                config.getEffectId(),
                runtime.open,
                runtime.passiveUniqueIds.size());
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 瞬时效果：begin 后下一帧即可移除
        return true;
    }

    @Override
    protected void onEnd() {
        // no-op
    }
}
