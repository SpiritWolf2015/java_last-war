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

    // 伤害过程拆分（用于调试/回放/客户端展示）
    private int baseDamage;
    private int damageAfterBonus;
    private int damageAfterDefense;
    private int finalDamage;

    // 标志位
    private boolean isCritical;
    private boolean isDodged;
    private boolean isLethal;
    private boolean isResisted;

    private float criticalMultiplier = 1.0f;
    private long occurTime;
    private String damageReason;

    private DamageType damageType;

    public DamageResult() {
        this.damageType = DamageType.UNKNOWN;
        this.occurTime = System.currentTimeMillis();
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
        this.damageAfterBonus = baseDamage;
        this.damageAfterDefense = baseDamage;
        this.finalDamage = baseDamage;

        this.isCritical = false;
        this.isDodged = false;
        this.isLethal = false;
        this.isResisted = false;

        this.damageType = DamageType.PHYSICAL;
        this.occurTime = System.currentTimeMillis();
    }

    /**
     * 便捷构造：只关心 attacker/defender/finalDamage/type。
     */
    public DamageResult(long attackerId, long defenderId, int finalDamage, DamageType damageType) {
        this(attackerId, defenderId,
                finalDamage, finalDamage, finalDamage, finalDamage,
                damageType,
                false, 1.0f,
                false, false, false,
                System.currentTimeMillis(), "");
    }

    /**
     * 兼容 DamageCalculator 中的“guid + 分段伤害值 + 标志位”的构造。
     */
    public DamageResult(long attackerId,
                       long defenderId,
                       int baseDamage,
                       int damageAfterBonus,
                       int damageAfterDefense,
                       int finalDamage,
                       DamageType damageType,
                       boolean isCritical,
                       float criticalMultiplier,
                       boolean isLethal,
                       boolean isDodged,
                       boolean isResisted,
                       long occurTime,
                       String damageReason) {
        this.attackerGuid = attackerId;
        this.targetGuid = defenderId;

        this.baseDamage = baseDamage;
        this.damageAfterBonus = damageAfterBonus;
        this.damageAfterDefense = damageAfterDefense;
        this.finalDamage = finalDamage;

        this.damageType = damageType != null ? damageType : DamageType.UNKNOWN;
        this.isCritical = isCritical;
        this.criticalMultiplier = criticalMultiplier;
        this.isLethal = isLethal;
        this.isDodged = isDodged;
        this.isResisted = isResisted;

        this.occurTime = occurTime;
        this.damageReason = damageReason;
    }

    // ==================== 主字段 Getter/Setter ====================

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

    public int getDamageAfterBonus() {
        return damageAfterBonus;
    }

    public void setDamageAfterBonus(int damageAfterBonus) {
        this.damageAfterBonus = damageAfterBonus;
    }

    public int getDamageAfterDefense() {
        return damageAfterDefense;
    }

    public void setDamageAfterDefense(int damageAfterDefense) {
        this.damageAfterDefense = damageAfterDefense;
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

    public boolean isLethal() {
        return isLethal;
    }

    public void setLethal(boolean lethal) {
        isLethal = lethal;
    }

    public boolean isResisted() {
        return isResisted;
    }

    public void setResisted(boolean resisted) {
        isResisted = resisted;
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

    // ==================== 兼容旧测试/旧字段命名 ====================

    public long getAttackerId() {
        return attackerGuid;
    }

    public long getDefenderId() {
        return targetGuid;
    }

    public long getTimestamp() {
        return occurTime;
    }

    public void setTimestamp(long timestamp) {
        this.occurTime = timestamp;
    }

    @Override
    public String toString() {
        String typeName = damageType != null ? damageType.getName() : "";
        return String.format(
                "DamageResult{attacker=%d, defender=%d, base=%d, bonus=%d, defense=%d, final=%d, type=%s, crit=%b, dodged=%b, lethal=%b, resisted=%b, time=%d, reason=%s}",
                attackerGuid,
                targetGuid,
                baseDamage,
                damageAfterBonus,
                damageAfterDefense,
                finalDamage,
                typeName,
                isCritical,
                isDodged,
                isLethal,
                isResisted,
                occurTime,
                damageReason
        );
    }
}
