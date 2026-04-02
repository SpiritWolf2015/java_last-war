package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * Hero 级“想放技能但当前距离不够”的持续追击运行态。
 * <p>
 * 对齐 C++ `CSSAI_Hero::m_pWantUseSkill` 的最小 Java 承载点：
 * 记录本次要追击施放的技能、目标，以及最近一次发起追击时的目标位置快照。
 */
public class HeroSkillChaseRuntime {

    private final long playerGuid;
    private final int skillId;
    private final long targetObjGuid;
    private volatile double targetX;
    private volatile double targetZ;
    private volatile long lastMoveIssueTimeMillis;

    public HeroSkillChaseRuntime(long playerGuid,
                                 int skillId,
                                 long targetObjGuid,
                                 double targetX,
                                 double targetZ,
                                 long lastMoveIssueTimeMillis) {
        this.playerGuid = playerGuid;
        this.skillId = skillId;
        this.targetObjGuid = targetObjGuid;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.lastMoveIssueTimeMillis = Math.max(0L, lastMoveIssueTimeMillis);
    }

    public long getPlayerGuid() {
        return playerGuid;
    }

    public int getSkillId() {
        return skillId;
    }

    public long getTargetObjGuid() {
        return targetObjGuid;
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

    public void updateMoveTarget(double targetX, double targetZ, long lastMoveIssueTimeMillis) {
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.lastMoveIssueTimeMillis = Math.max(0L, lastMoveIssueTimeMillis);
    }
}
