package com.gzc.just.play.last.war.sceneserver.battle.effect;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗内效果调度器（对齐 C++ CSSEffectMgr 的最小闭环）。
 *
 * <p>当前职责：
 * <ul>
 *   <li>统一管理效果实例的 begin/update/end 生命周期</li>
 *   <li>让效果生命周期不依赖于 {@code Skill} 状态机（技能结束后，DOT/HOT/延迟命中仍可继续）</li>
 * </ul>
 *
 */
public class BattleEffectManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleEffectManager.class);

    private final BattleSession session;

    /** waiting 队列：到点后 begin 并进入 active 队列（对齐 C++ m_WaitingEffectMap）。 */
    private final List<WaitingEntry> waitingEffects = new ArrayList<>();

    /** 当前处于 update 阶段的效果（对齐 C++ m_UpdateEffectMap）。 */
    private final List<SkillEffect> activeEffects = new ArrayList<>();

    private static final class WaitingEntry {
        private final SkillEffect effect;
        private final long triggerAtMillis;

        private WaitingEntry(SkillEffect effect, long triggerAtMillis) {
            this.effect = effect;
            this.triggerAtMillis = triggerAtMillis;
        }
    }

    public BattleEffectManager(BattleSession session) {
        this.session = session;
    }

    /**
     * 添加一个效果实例到战斗内统一调度。
     *
     * <p>必须在 battle 线程调用。
     */
    public void addEffect(SkillEffect effect, long nowMillis) {
        addEffect(effect, nowMillis, -1);
    }

    /**
     * 添加一个效果实例到战斗内统一调度，并允许链路层覆盖延迟（对齐 C++ `SSNextSkillEffectCfg.n32Delay`）。
     */
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        if (effect == null) {
            return;
        }
        if (effect.isForceStop()) {
            return;
        }
        if (session != null) {
            effect.bindBattleSession(session);
        }
        LOGGER.info("[SKILL_EFFECT] add: battleId={} effect={} effectId={} uniqueId={}",
                session != null ? session.getBattleId() : 0L,
                effect.getClass().getSimpleName(),
                effect.getConfig() != null ? effect.getConfig().getEffectId() : 0,
                effect.getUniqueId());
        if (effect.getUniqueId() == 0 && session != null) {
            effect.setUniqueId(session.nextUniqueEffectId());
        }


        int delayMs;
        if (triggerDelayOverrideMs >= 0) {
            delayMs = Math.max(0, triggerDelayOverrideMs);
        } else {
            delayMs = 0;
            if (effect.getConfig() != null) {
                delayMs = Math.max(0, effect.getConfig().getTriggerDelay());
            }
        }

        if (delayMs > 0) {
            long triggerAt = nowMillis + (long) delayMs;
            // 先将 startTime 预设为“预计 begin 时刻”，等真正 begin 时再对齐到本帧 nowMillis。
            effect.setStartTime(triggerAt);
            waitingEffects.add(new WaitingEntry(effect, triggerAt));
            return;
        }

        effect.setStartTime(nowMillis);
        beginAndActivate(effect);
    }


    /**
     * 统一心跳驱动效果：
     * - 先驱动 waiting 队列到点触发（Begin 并搬运到 active）
     * - 再驱动 active 队列 Update/End
     */
    public void tick(long nowMillis, int tickSpan) {
        // waiting -> active（等待态转为生效态）
        if (!waitingEffects.isEmpty()) {
            for (int i = waitingEffects.size() - 1; i >= 0; i--) {
                WaitingEntry w = waitingEffects.get(i);
                if (w == null || w.effect == null) {
                    waitingEffects.remove(i);
                    continue;
                }
                if (nowMillis < w.triggerAtMillis) {
                    continue;
                }

                waitingEffects.remove(i);

                SkillEffect e = w.effect;
                if (e.isForceStop()) {
                    continue;
                }

                // 实际 begin 时刻可能略晚于 triggerAt；以当前帧 nowMillis 作为 startTime 起点。
                e.setStartTime(nowMillis);
                beginAndActivate(e);
            }
        }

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
                LOGGER.debug("[BATTLE_EFFECT] update failed: battleId={} effectId={} uniqueId={} caster={}",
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
                LOGGER.debug("[BATTLE_EFFECT] end failed: battleId={} effectId={} uniqueId={} caster={}",
                        session != null ? session.getBattleId() : 0,
                        e.getConfig() != null ? e.getConfig().getEffectId() : 0,
                        e.getUniqueId(),
                        e.getCaster() != null ? e.getCaster().getObjectId() : 0,
                        ex);
            }
            activeEffects.remove(i);
        }
    }

    private void beginAndActivate(SkillEffect effect) {
        long effectTime = effect != null ? effect.getStartTime() : 0L;
        try {
            effect.begin();
            activeEffects.add(effect);
            effect.checkAndApplyCooldown(effectTime);
        } catch (Exception e) {
            LOGGER.debug("[BATTLE_EFFECT] begin failed: battleId={} effectId={} uniqueId={} caster={}",
                    session != null ? session.getBattleId() : 0,
                    effect.getConfig() != null ? effect.getConfig().getEffectId() : 0,
                    effect.getUniqueId(),
                    effect.getCaster() != null ? effect.getCaster().getObjectId() : 0,
                    e);
            try {
                effect.checkAndApplyCooldown(effectTime);
            } catch (Exception ignore) {
                // no-op
            }
            try {
                effect.end();
            } catch (Exception ignore) {
                // no-op
            }
        }
    }


    public int getActiveEffectCount() {
        return activeEffects.size();
    }

    public int getWaitingEffectCount() {
        return waitingEffects.size();
    }
}
