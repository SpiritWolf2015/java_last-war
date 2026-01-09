package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 伤害结果类
 */
public class DamageResult {

    // ===== 兼容两套调用风格：对象引用 + guid =====
    private GameUnit attacker;
    private GameUnit target;

    private long attackerGuid;
    private long targetGuid;

    private int skillId;
    private int baseDamage;
    private int finalDamage;

    private boolean isCritical;
    private boolean isDodged;

    private float criticalMultiplier = 1.0f;
    private long occurTime;
    private String damageReason;

    private DamageType damageType;

    public DamageResult() {
        this.damageType = DamageType.UNKNOWN;
    }

    /**
     * 旧版简化构造：以对象引用为主。
     */
    public DamageResult(GameUnit attacker, GameUnit target, int skillId, int baseDamage) {
        this.attacker = attacker;
        this.target = target;
        this.attackerGuid = attacker != null ? attacker.getObjectId() : 0L;
        this.targetGuid = target != null ? target.getObjectId() : 0L;
        this.skillId = skillId;
        this.baseDamage = baseDamage;
        this.finalDamage = baseDamage;
        this.isCritical = false;
        this.isDodged = false;
        this.damageType = DamageType.PHYSICAL;
        this.occurTime = System.currentTimeMillis();
    }

    /**
     * 兼容 DamageCalculator 中的“guid + 多段伤害值 + 标志位”的构造。
     *
     * 参数语义在历史版本中存在差异；当前实现只保留编译所需字段（baseDamage/finalDamage/damageType/标志位/时间/原因）。
     */
    public DamageResult(long attackerGuid,
                       long targetGuid,
                       int baseDamage,
                       int finalDamage,
                       int ignored1,
                       int ignored2,
                       DamageType damageType,
                       boolean isCritical,
                       float criticalMultiplier,
                       boolean ignoredFlag1,
                       boolean isDodged,
                       boolean ignoredFlag2,
                       long occurTime,
                       String damageReason) {
        this.attackerGuid = attackerGuid;
        this.targetGuid = targetGuid;
        this.baseDamage = baseDamage;
        this.finalDamage = finalDamage;
        this.damageType = damageType != null ? damageType : DamageType.UNKNOWN;
        this.isCritical = isCritical;
        this.criticalMultiplier = criticalMultiplier;
        this.isDodged = isDodged;
        this.occurTime = occurTime;
        this.damageReason = damageReason;
    }

    public GameUnit getAttacker() {
        return attacker;
    }

    public void setAttacker(GameUnit attacker) {
        this.attacker = attacker;
        this.attackerGuid = attacker != null ? attacker.getObjectId() : this.attackerGuid;
    }

    public GameUnit getTarget() {
        return target;
    }

    public void setTarget(GameUnit target) {
        this.target = target;
        this.targetGuid = target != null ? target.getObjectId() : this.targetGuid;
    }

    public long getAttackerGuid() {
        return attackerGuid;
    }

    public void setAttackerGuid(long attackerGuid) {
        this.attackerGuid = attackerGuid;
    }

    public long getTargetGuid() {
        return targetGuid;
    }

    public void setTargetGuid(long targetGuid) {
        this.targetGuid = targetGuid;
    }

    public int getSkillId() {
        return skillId;
    }

    public void setSkillId(int skillId) {
        this.skillId = skillId;
    }

    public int getBaseDamage() {
        return baseDamage;
    }

    public void setBaseDamage(int baseDamage) {
        this.baseDamage = baseDamage;
    }

    public int getFinalDamage() {
        return finalDamage;
    }

    public void setFinalDamage(int finalDamage) {
        this.finalDamage = finalDamage;
    }

    public boolean isCritical() {
        return isCritical;
    }

    public void setCritical(boolean critical) {
        isCritical = critical;
    }

    public boolean isDodged() {
        return isDodged;
    }

    public void setDodged(boolean dodged) {
        isDodged = dodged;
    }

    public float getCriticalMultiplier() {
        return criticalMultiplier;
    }

    public void setCriticalMultiplier(float criticalMultiplier) {
        this.criticalMultiplier = criticalMultiplier;
    }

    public long getOccurTime() {
        return occurTime;
    }

    public void setOccurTime(long occurTime) {
        this.occurTime = occurTime;
    }

    public String getDamageReason() {
        return damageReason;
    }

    public void setDamageReason(String damageReason) {
        this.damageReason = damageReason;
    }

    public DamageType getDamageType() {
        return damageType;
    }

    public void setDamageType(DamageType damageType) {
        this.damageType = damageType;
    }
}
