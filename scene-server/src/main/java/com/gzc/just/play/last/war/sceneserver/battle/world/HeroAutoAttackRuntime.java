package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * Hero 级自动普攻运行态。
 * <p>
 * 对齐 C++ `CSSAI_Hero::m_ifAutoAttack` 的 Java 承载点：
 * 除了记录“已进入自动普攻流程”之外，还保留 `Pursue/UseSkill` 最小两态、
 * 最近一次追击目标点，以及 500ms 节流用的 move issue 时间戳。
 */
public class HeroAutoAttackRuntime {

    public enum AttackState {
        PURSUE,
        USE_SKILL
    }

    private final long playerGuid;
    private long targetObjGuid;
    private long startedAtMillis;
    private AttackState attackState;
    private double targetX;
    private double targetZ;
    private long lastMoveIssueTimeMillis;

    public HeroAutoAttackRuntime(long playerGuid, long targetObjGuid, long startedAtMillis) {
        this.playerGuid = playerGuid;
        this.targetObjGuid = targetObjGuid;
        this.startedAtMillis = Math.max(0L, startedAtMillis);
        this.attackState = AttackState.PURSUE;
        this.targetX = 0d;
        this.targetZ = 0d;
        this.lastMoveIssueTimeMillis = 0L;
    }

    public long getPlayerGuid() {
        return playerGuid;
    }

    public long getTargetObjGuid() {
        return targetObjGuid;
    }

    public long getStartedAtMillis() {
        return startedAtMillis;
    }

    public AttackState getAttackState() {
        return attackState;
    }

    public double getTargetX() {
        return targetX;
    }

    public double getTargetZ() {
        return targetZ;
    }

    public long getLastMoveIssueTimeMillis() {
        return lastMoveIssueTimeMillis;
    }

    public void retarget(long targetObjGuid, long nowMillis) {
        this.targetObjGuid = targetObjGuid;
        this.startedAtMillis = Math.max(0L, nowMillis);
        this.attackState = AttackState.PURSUE;
        this.targetX = 0d;
        this.targetZ = 0d;
        this.lastMoveIssueTimeMillis = 0L;
    }

    public void enterPursue(double targetX, double targetZ) {
        this.attackState = AttackState.PURSUE;
        this.targetX = targetX;
        this.targetZ = targetZ;
    }

    public void markMoveIssued(double targetX, double targetZ, long nowMillis) {
        this.attackState = AttackState.PURSUE;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.lastMoveIssueTimeMillis = Math.max(0L, nowMillis);
    }

    public void enterUseSkill() {
        this.attackState = AttackState.USE_SKILL;
    }
}

