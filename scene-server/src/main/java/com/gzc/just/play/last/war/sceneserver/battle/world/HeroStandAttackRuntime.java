package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * Hero 级站立普攻兜底运行态。
 * <p>
 * 对齐 C++ `CSSAI_Hero::m_ifStandAttack`：
 * 仅用于标记“最近一次站立普攻链仍处于 release/cooldown 尾窗中”，
 * 不承载追击、切目标或持续自动攻击两态。
 */
public class HeroStandAttackRuntime {

    private final long playerGuid;

    private long startedAtMillis;

    public HeroStandAttackRuntime(long playerGuid, long startedAtMillis) {
        this.playerGuid = playerGuid;
        this.startedAtMillis = Math.max(0L, startedAtMillis);
    }

    public long getPlayerGuid() {
        return playerGuid;
    }

    public long getStartedAtMillis() {
        return startedAtMillis;
    }

    public void refresh(long nowMillis) {
        this.startedAtMillis = Math.max(0L, nowMillis);
    }
}
