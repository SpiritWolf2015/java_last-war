package com.gzc.just.play.last.war.sceneserver.battle.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 战斗内效果调度器（对齐 C++ CSSEffectMgr 的最小闭环）。
 *
 * <p>当前职责：
 * <ul>
 *   <li>统一管理效果实例的 begin/update/end 生命周期</li>
 *   <li>让效果生命周期不依赖于 {@code Skill} 状态机（技能结束后，DOT/HOT/延迟命中仍可继续）</li>
 * </ul>
 *
 * <p>注意：
 * <ul>
 *   <li>延迟触发目前通过 {@code SkillEffectFactory.DelayedSkillEffect} 包装实现；
 *       后续若要完全对齐 C++ 的 waiting/update 两个队列，可再把 delay 下沉到本管理器。</li>
 * </ul>
 */
public class BattleEffectManager {

    private static final Logger log = LoggerFactory.getLogger(BattleEffectManager.class);

    private final BattleSession session;

    /** 当前处于 update 阶段的效果（包含延迟包装 effect）。 */
    private final List<SkillEffect> activeEffects = new ArrayList<>();

    public BattleEffectManager(BattleSession session) {
        this.session = session;
    }

    /**
     * 添加一个效果实例到战斗内统一调度。
     *
     * <p>必须在 battle 线程调用。
     */
    public void addEffect(SkillEffect effect, long nowMillis) {
        if (effect == null) {
            return;
        }
        if (effect.isForceStop()) {
            return;
        }
        if (effect.getUniqueId() == 0 && session != null) {
            effect.setUniqueId(session.nextUniqueEffectId());
        }

        try {
            effect.begin();
            activeEffects.add(effect);
        } catch (Exception e) {
            log.debug("[BATTLE_EFFECT] begin failed: battleId={} effectId={} uniqueId={} caster={}",
                    session != null ? session.getBattleId() : 0,
                    effect.getConfig() != null ? effect.getConfig().getEffectId() : 0,
                    effect.getUniqueId(),
                    effect.getCaster() != null ? effect.getCaster().getObjectId() : 0,
                    e);
            try {
                effect.end();
            } catch (Exception ignore) {
                // no-op
            }
        }
    }

    /**
     * 统一心跳驱动效果。
     */
    public void tick(long nowMillis, int tickSpan) {
        if (activeEffects.isEmpty()) {
            return;
        }

        for (int i = activeEffects.size() - 1; i >= 0; i--) {
            SkillEffect e = activeEffects.get(i);
            if (e == null) {
                activeEffects.remove(i);
                continue;
            }

            boolean remove;
            try {
                remove = e.update(nowMillis, tickSpan);
            } catch (Exception ex) {
                remove = true;
                log.debug("[BATTLE_EFFECT] update failed: battleId={} effectId={} uniqueId={} caster={}",
                        session != null ? session.getBattleId() : 0,
                        e.getConfig() != null ? e.getConfig().getEffectId() : 0,
                        e.getUniqueId(),
                        e.getCaster() != null ? e.getCaster().getObjectId() : 0,
                        ex);
            }

            if (!remove) {
                continue;
            }

            try {
                e.end();
            } catch (Exception ex) {
                log.debug("[BATTLE_EFFECT] end failed: battleId={} effectId={} uniqueId={} caster={}",
                        session != null ? session.getBattleId() : 0,
                        e.getConfig() != null ? e.getConfig().getEffectId() : 0,
                        e.getUniqueId(),
                        e.getCaster() != null ? e.getCaster().getObjectId() : 0,
                        ex);
            }
            activeEffects.remove(i);
        }
    }

    public int getActiveEffectCount() {
        return activeEffects.size();
    }
}
