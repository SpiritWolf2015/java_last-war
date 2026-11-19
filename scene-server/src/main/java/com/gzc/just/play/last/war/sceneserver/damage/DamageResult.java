package com.gzc.just.play.last.war.sceneserver.damage;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 伤害结果类。兼容别名与调试展示见 {@link DamageResultService}。
 */
@Getter
@Setter
public class DamageResult implements InBattlePojo {

    // ===== 兼容两套调用风格：对象引用 + guid =====
    @Setter(AccessLevel.NONE)
    private GameUnit attacker;

    @Setter(AccessLevel.NONE)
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

}
