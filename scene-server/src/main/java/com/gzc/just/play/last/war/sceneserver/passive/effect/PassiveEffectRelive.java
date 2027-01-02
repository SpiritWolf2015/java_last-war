package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 复活/回生（对齐 C++ `SSPassitiveEffect_Relive`）。
 * <p>
 * Trigger 记录开始时间，并进入回生状态；OnHeartBeat 等待一段时间后回补 HP/MP 并结束回生。
 */
public class PassiveEffectRelive implements PassiveEffect {

        private final PassiveEffectConfig cfg;

    /** 本场单位能力域访问回退服务，由被动效果工厂下传。 */
    private final BattleUnitAccessFallbackService accessFallback;

    /** owner 为 null 时，依然可以在 trigger 时从参数传入 owner。这里持有只是便于心跳时兜底。 */
    private final GameUnit ownerRef;

    private final UnitCapabilityProviderAccess capabilityProvider;

    private boolean triggered;

    private boolean finished;

    private long reliveAtMillis;

    public PassiveEffectRelive(PassiveEffectConfig cfg, GameUnit ownerRef,
        UnitCapabilityProviderAccess capabilityProvider, BattleUnitAccessFallbackService accessFallback) {
        this.cfg = cfg;
        this.accessFallback = accessFallback;
        this.ownerRef = ownerRef;
        this.capabilityProvider = capabilityProvider;
        this.triggered = false;
        this.finished = false;
        this.reliveAtMillis = 0;
    }

    /** 解析本场战斗能力域，未下传回退服务时落到单位所属战斗。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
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
        // 对齐 C++ CSSPassiveEffect_Relive::Trigger（SSPassitiveEffect_Relive.cpp:19-23）：
        // 只有 NPC 才进入回生动作（TryCastToNPC 非空）。对英雄进入回生态会抢走
        // CSSHero::CheckDeadState 的死亡计时，导致英雄原地低血复活而不是泉水满血复活。
        if (o instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) {
            capabilityProvider.getLifecycle(o).beginReliving(o, reliveAtMillis);
        }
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

        // 到点后回生：只有 NPC 会被这个被动效果复活（对齐 C++ TryCastToNPC 的分支）。
        // 英雄的死亡复活 SHALL 走 CSSHero::CheckDeadState 到 AskRebornHero（泉水满血满蓝），
        // 这里对英雄只结束回生态，SHALL NOT 原地低血复活。
        if (o.isDead() && o instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) {
            // 对齐 C++：base + ((float)percent*max/1000) 并在赋值到 INT32 时截断。
            int targetHp = cfg.getHpBase() + (int) (cfg.getHpPercentPermille() * (o.getMaxHealth() / 1000.0f));
            int targetMp = cfg.getMpBase() + (int) (cfg.getMpPercentPermille() * (o.getMaxMana() / 1000.0f));
            combatAccess(o).reviveTo(o, targetHp, targetMp);
        }

        capabilityProvider.getLifecycle(o).endReliving(o);
        finished = true;
    }

    @Override
    public boolean isFinished() {
        return finished;
    }
}
