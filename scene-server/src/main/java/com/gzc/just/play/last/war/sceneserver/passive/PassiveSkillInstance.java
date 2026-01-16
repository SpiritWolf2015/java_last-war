package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 被动技能运行时实例（对齐 C++ CSSPassiveSkill）。
 */
public class PassiveSkillInstance {

    private final PassiveSkillConfig cfg;
    private final BattleSession session;

    private long uniqueId;
    private GameUnit owner;

    private long lastEffectTimeMillis;
    private int triggerTimesCounter;

    private volatile boolean expired;

    public PassiveSkillInstance(PassiveSkillConfig cfg, BattleSession session) {
        this.cfg = cfg;
        this.session = session;
        this.lastEffectTimeMillis = 0;
        this.triggerTimesCounter = 0;
        this.expired = false;
    }

    public PassiveSkillConfig getCfg() {
        return cfg;
    }

    public long getUniqueId() {
        return uniqueId;
    }

    public void setUniqueId(long uniqueId) {
        this.uniqueId = uniqueId;
    }

    public GameUnit getOwner() {
        return owner;
    }

    public void setOwner(GameUnit owner) {
        this.owner = owner;
    }

    public void markExpired() {
        this.expired = true;
    }

    public boolean isExpired() {
        return expired;
    }

    public void onAdd(long nowMillis) {
        if (session == null || owner == null || cfg == null) {
            return;
        }
        List<Integer> start = cfg.getStartNextEffectIds();
        if (start != null && !start.isEmpty()) {
            session.addEffectsFromCfg(start, owner, Collections.singletonList(owner), nowMillis);
        }

        // 对齐 C++：初始 lastEffectTime = now - cd（允许立刻触发）
        int cd = cfg.getCooldownMs();
        this.lastEffectTimeMillis = Math.max(0, nowMillis - Math.max(0, cd));
    }

    public void onRemove(long nowMillis) {
        if (session == null || owner == null || cfg == null) {
            return;
        }
        List<Integer> end = cfg.getEndNextEffectIds();
        if (end != null && !end.isEmpty()) {
            session.addEffectsFromCfg(end, owner, Collections.singletonList(owner), nowMillis);
        }
    }

    public void trigger(PassiveSkillTriggerType type,
                        GameUnit triggerTarget,
                        int para1,
                        int para2,
                        int para3,
                        long nowMillis,
                        Random rng) {
        if (expired) {
            return;
        }
        if (cfg == null || owner == null || session == null) {
            return;
        }
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }

        // 死亡检测：死亡时不触发（除非配置允许）
        if (owner.isDead() && !cfg.isEffectWhenDead()) {
            return;
        }

        // 冷却检查
        int cd = cfg.getCooldownMs();
        if (cd > 0) {
            if (nowMillis < (lastEffectTimeMillis + cd)) {
                return;
            }
        }

        // 概率触发
        int rate = cfg.getTriggerRatePermille();
        if (rate > 0 && rate < 1000) {
            int r = rng != null ? rng.nextInt(1000) : new Random().nextInt(1000);
            if (r >= rate) {
                return;
            }
        }

        // 触发频率：每 N 次事件触发一次
        int interval = Math.max(1, cfg.getTriggerInterval());
        triggerTimesCounter++;
        if (triggerTimesCounter < interval) {
            return;
        }
        triggerTimesCounter = 0;

        // 刷新 CD
        if (cd > 0) {
            lastEffectTimeMillis = nowMillis;
        }

        // 选择目标
        List<GameUnit> selected = new ArrayList<>(2);
        switch (cfg.getTargetType()) {
            case TRIGGER:
                if (triggerTarget != null) {
                    selected.add(triggerTarget);
                }
                break;
            case BOTH:
                selected.add(owner);
                if (triggerTarget != null && triggerTarget != owner) {
                    selected.add(triggerTarget);
                }
                break;
            case SELF:
            default:
                selected.add(owner);
                break;
        }

        List<Integer> next = cfg.getTriggerNextEffectIds();
        if (next == null || next.isEmpty() || selected.isEmpty()) {
            return;
        }

        for (GameUnit t : selected) {
            if (t == null) {
                continue;
            }
            session.addEffectsFromCfg(next, owner, Collections.singletonList(t), nowMillis);
        }
    }
}
