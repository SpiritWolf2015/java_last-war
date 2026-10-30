package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 复活/回生（对齐 C++ `SSPassitiveEffect_Relive`）。
 * <p>
 * Trigger 记录开始时间，并进入回生状态；OnHeartBeat 等待一段时间后回补 HP/MP 并结束回生。
 */
public class PassiveEffectRelive implements PassiveEffect {

    private final PassiveEffectConfig cfg;

    /** owner 为 null 时，依然可以在 trigger 时从参数传入 owner。这里持有只是便于心跳时兜底。 */
    private final GameUnit ownerRef;

    private boolean triggered;

    private boolean finished;

    private long reliveAtMillis;

    public PassiveEffectRelive(PassiveEffectConfig cfg, GameUnit ownerRef) {
        this.cfg = cfg;
        this.ownerRef = ownerRef;
        this.triggered = false;
        this.finished = false;
        this.reliveAtMillis = 0;
    }

    @Override
    public PassiveEffectType getType() {
        return PassiveEffectType.RELIVE;
    }

    @Override
    public void trigger(GameUnit owner, GameUnit target, int para1, int para2, int para3, long nowMillis) {
        if (finished) {
            return;
        }
        GameUnit o = owner != null ? owner : ownerRef;
        if (o == null) {
            return;
        }
        // 只有在死亡后才进入回生。
        if (!o.isDead()) {
            return;
        }

        triggered = true;
        reliveAtMillis = nowMillis + Math.max(0, cfg.getWaitMillis());
        o.beginReliving(reliveAtMillis);
    }

    @Override
    public boolean isLongTimeEffect() {
        return true;
    }

    @Override
    public void onHeartBeat(long nowMillis, int tickSpan) {
        if (!triggered || finished) {
            return;
        }
        if (nowMillis < reliveAtMillis) {
            return;
        }

        GameUnit o = ownerRef;
        if (o == null) {
            finished = true;
            return;
        }

        // 到点后回生：若还处于死亡态，则 revive 并把 HP/MP 拉到目标值。
        if (o.isDead()) {
            // 对齐 C++：base + ((float)percent*max/1000) 并在赋值到 INT32 时截断。
            int targetHp = cfg.getHpBase() + (int) (cfg.getHpPercentPermille() * (o.getMaxHealth() / 1000.0f));
            int targetMp = cfg.getMpBase() + (int) (cfg.getMpPercentPermille() * (o.getMaxMana() / 1000.0f));
            o.reviveTo(targetHp, targetMp);
        }

        o.endReliving();
        finished = true;
    }

    @Override
    public boolean isFinished() {
        return finished;
    }
}
