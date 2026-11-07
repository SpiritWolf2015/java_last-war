package com.gzc.just.play.last.war.sceneserver.battle.combat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

/**
 * 战斗单位逻辑服务：承接从 GameUnit 贫血化迁出的状态变更逻辑。
 *
 * <p>当前承载复活状态计时（3c）与伤害 / 治疗计算链（3a）；死亡复活多态链按 3b 子批迁入。
 * 无状态，由本场 BattleSession 持有，调用方经 BattleLifecycleAccess / BattleCombatAccess
 * 窄接口访问，不提供跨战斗的全局反查入口。方法体与迁移前 GameUnit 的实现逐句对齐，
 * 仅把隐式 this 换成显式 unit，确保战斗语义、数值与 C++ 对齐结论不变。
 */
public class BattleUnitCombatService implements InBattleService, BattleCombatAccess {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitCombatService.class);

    /**
     * 进入回生动作 / 中间态，对齐迁移前 GameUnit.beginReliving。
     *
     * @param unit 目标单位
     * @param reliveEndTimeMillis 回生到期时间（毫秒），负值按 0 处理
     */
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        unit.setReliving(true);
        unit.setReliveEndTimeMillis(Math.max(0, reliveEndTimeMillis));
    }

    /**
     * 结束回生动作 / 中间态，对齐迁移前 GameUnit.endReliving。
     *
     * @param unit 目标单位
     */
    public void endReliving(GameUnit unit) {
        unit.setReliving(false);
        unit.setReliveEndTimeMillis(0);
    }

    /** 受到伤害（无攻击者），对齐迁移前 GameUnit.takeDamage(int)。 */
    public void takeDamage(GameUnit unit, int damage) {
        takeDamage(unit, damage, null);
    }

    /** 受到伤害（带攻击者），对齐迁移前 GameUnit.takeDamage(int, GameUnit)。 */
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        if (!unit.isAlive() || unit.isDead()) {
            return;
        }

        int rawDamage = Math.max(0, damage);
        if (rawDamage <= 0) {
            return;
        }

        // 统一“原始伤害 -> 护甲穿透 -> 防御减伤”链路：对齐 C++ ApplyHurt 的 defFactor 曲线。
        int penetration = (attacker != null) ? attacker.getArmorPenetration() : 0;
        int penetrationPercentPermille = (attacker != null) ? attacker.getArmorPenetrationPercentPermille() : 0;

        float afterDefense = AttributeCalculator.calculateDamageReductionCxx(
            rawDamage,
            unit.getPhysicalDefense(),
            penetration,
            penetrationPercentPermille);

        // 兼容历史字段：全局伤害减免率（万分比）。
        // 注意：C++ ApplyHurt 里主要是“分类型 ReduceNum/ReducePercent”，全局字段仅作为 Java 侧保留扩展。
        int finalDamage = BattleMath.truncToInt(afterDefense);
        if (unit.getDamageReduceRate() > 0) {
            float r = Math.max(0f, 1.0f - (unit.getDamageReduceRate() / 10000.0f));
            finalDamage = BattleMath.truncToInt(finalDamage * r);
        }

        if (finalDamage < 0) {
            finalDamage = 0;
        }

        // 对齐 C++ ApplyHurt：即使不是通过 DamageEffect 进入，这里也应触发 Hurted/SkillHurt 等被动链。
        takeFinalDamageWithPassive(unit, finalDamage, attacker, false, false, rawDamage,
            System.currentTimeMillis());
    }

    /** 受到最终伤害（带攻击者），对齐迁移前 GameUnit.takeFinalDamage(int, GameUnit)。 */
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        if (!unit.isAlive() || unit.isDead()) {
            return;
        }
        if (damage <= 0) {
            return;
        }

        int actualDamage = damage;
        int beforeHp = unit.getCurrentHealth();
        long now = System.currentTimeMillis();
        unit.setLastDamageTakenTimeMillis(now);
        unit.setHealthRecoverAccumulator(0);
        unit.setLastHealthRecoverTime(now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        unit.updateShieldState(now);
        int absorbed = 0;
        if (unit.getShieldValueRaw() > 0) {
            absorbed = Math.min(unit.getShieldValueRaw(), actualDamage);
            unit.setShieldValue(unit.getShieldValueRaw() - absorbed);
            actualDamage -= absorbed;
            if (unit.getShieldValueRaw() <= 0) {
                unit.setShieldValue(0);
                unit.setShieldExpireTimeMillis(0);
            }
        }

        if (actualDamage <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", unit.getObjectId(),
                damage, absorbed, unit.getShieldValueRaw());
            return;
        }

        unit.setCurrentHealth(unit.getCurrentHealth() - actualDamage);
        unit.setTotalDamageReceived(unit.getTotalDamageReceived() + actualDamage);

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ChangeCurHP(..., SkillHurt, -value) 的默认口径。
        unit.setLastHpChangeReason(GSToGC.HPMPChangeReason.SkillHurt);

        // 对齐 C++ CSSNPC::ChangeCurHP：NPC 在“被扣血但未死亡”时，会把 CurEnemyGUID 记为伤害来源。
        if (attacker != null && actualDamage > 0 && unit.isNPC() && unit.getCurrentHealth() > 0) {
            unit.setCurrentEnemyObjGuid(attacker.getObjectId());
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", unit.getObjectId(),
            actualDamage, unit.getCurrentHealth(), absorbed);

        unit.recordDamageTakenForRobotAi(actualDamage, attacker, now);
        unit.notifyDamageTaken(actualDamage);

        boolean died = false;
        if (unit.getCurrentHealth() <= 0) {
            unit.die(attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", unit.getObjectId(), attacker.getObjectId());
            }
        }

        unit.recordKillIfNeeded(attacker, beforeHp, died);
    }

    /** 受到最终伤害（无攻击者），对齐迁移前 GameUnit.takeFinalDamage(int)。 */
    public void takeFinalDamage(GameUnit unit, int damage) {
        takeFinalDamage(unit, damage, null);
    }

    /**
     * 受到最终伤害并补齐 C++ ApplyHurt 的被动触发链，对齐迁移前
     * GameUnit.takeFinalDamageWithPassive(6 参)。
     *
     * @param unit 受击单位
     * @param damage 最终伤害
     * @param attacker 攻击者
     * @param normalAttack 是否普攻
     * @param critical 是否暴击
     * @param rawHurtValue 减伤前 / 公式计算后的入参伤害（对齐 C++ ApplyHurt 的 n32HurtValue）
     * @param currentTimeMillis 当前时间（ms）
     * @return 实际扣血量
     */
    public int takeFinalDamageWithPassive(GameUnit unit, int damage,
        GameUnit attacker, boolean normalAttack, boolean critical,
        int rawHurtValue, long currentTimeMillis) {

        if (!unit.isAlive() || unit.isDead()) {
            return 0;
        }
        if (damage <= 0) {
            return 0;
        }

        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();
        int beforeHp = unit.getCurrentHealth();
        int remaining = damage;
        unit.setLastDamageTakenTimeMillis(now);
        unit.setHealthRecoverAccumulator(0);
        unit.setLastHealthRecoverTime(now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        unit.updateShieldState(now);
        int absorbed = 0;
        if (unit.getShieldValueRaw() > 0) {
            absorbed = Math.min(unit.getShieldValueRaw(), remaining);
            unit.setShieldValue(unit.getShieldValueRaw() - absorbed);
            remaining -= absorbed;
            if (unit.getShieldValueRaw() <= 0) {
                unit.setShieldValue(0);
                unit.setShieldExpireTimeMillis(0);
            }
        }

        if (remaining <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", unit.getObjectId(),
                damage, absorbed, unit.getShieldValueRaw());
            return 0;
        }

        int appliedDamage = remaining;
        unit.setCurrentHealth(unit.getCurrentHealth() - appliedDamage);

        boolean died = false;
        if (unit.getCurrentHealth() <= 0) {
            unit.die(attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", unit.getObjectId(), attacker.getObjectId());
            }
        }

        int afterHp = Math.max(0, unit.getCurrentHealth());
        int actualDamage = Math.max(0, beforeHp - afterHp);

        if (actualDamage > 0) {
            unit.setTotalDamageReceived(unit.getTotalDamageReceived() + actualDamage);
        }

        // 对齐 C++ ApplyHurt：attacker.CurAtkGUID / victim.CurEnemyGUID 仅在有效扣血时更新。
        if (attacker != null && actualDamage > 0) {
            attacker.setCurrentAttackerObjGuid(unit.getObjectId());
            unit.setCurrentEnemyObjGuid(attacker.getObjectId());
        }

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ApplyHurt。
        if (actualDamage > 0) {
            if (normalAttack) {
                unit.setLastHpChangeReason(critical
                    ? GSToGC.HPMPChangeReason.BloastHurt
                    : GSToGC.HPMPChangeReason.NormalHurt);
            } else {
                unit.setLastHpChangeReason(GSToGC.HPMPChangeReason.SkillHurt);
            }
        }

        // 对齐 C++：暴击时额外广播 NotifyBlastHurt（用于客户端表现）。
        if (critical && actualDamage > 0) {
            BattleUnitContext s = unit.getSession();
            if (s == null && attacker != null) {
                s = attacker.getSession();
            }
            if (s != null) {
                s.notifyBlastHurt(unit.getObjectId(), actualDamage);
            }
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", unit.getObjectId(),
            actualDamage, unit.getCurrentHealth(), absorbed);

        if (actualDamage > 0) {
            unit.recordDamageTakenForRobotAi(actualDamage, attacker, now);
            unit.notifyDamageTaken(actualDamage);
        }

        // 对齐 C++ 被动触发链（ApplyHurt 的末尾触发）。
        BattleUnitContext session = attacker != null ? attacker.getSession() : unit.getSession();
        if (session == null) {
            session = unit.getSession();
        }
        PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;

        if (pm != null && attacker != null) {
            int raw = rawHurtValue > 0 ? rawHurtValue : damage;
            raw = Math.max(0, raw);

            // 对齐 C++：致死链里的 Die / TargetDie 先于 Hurted / NormalAttackHurt / SkillHurt。
            if (died && beforeHp > 0) {
                pm.trigger(unit, PassiveSkillTriggerType.DIE, attacker, 0, 0, 0, now);
                pm.trigger(attacker, PassiveSkillTriggerType.TARGET_DIE, unit, 0, 0, 0, now);
            }

            if (actualDamage > 0) {
                pm.trigger(unit, PassiveSkillTriggerType.HURTED, attacker, raw, 0, 0, now);
                pm.trigger(attacker,
                    normalAttack ? PassiveSkillTriggerType.NORMAL_ATTACK_HURT
                        : PassiveSkillTriggerType.SKILL_HURT,
                    unit, raw, 0, 0, now);
            }
        }

        unit.recordKillIfNeeded(attacker, beforeHp, died);
        return actualDamage;
    }

    /** 4 参重载，对齐迁移前 GameUnit.takeFinalDamageWithPassive(4 参)。 */
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, int rawHurtValue) {
        return takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, false, rawHurtValue,
            System.currentTimeMillis());
    }

    /** 5 参重载，对齐迁移前 GameUnit.takeFinalDamageWithPassive(5 参)。 */
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue) {
        return takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue,
            System.currentTimeMillis());
    }

    /** 治疗，对齐迁移前 GameUnit.heal(int)。 */
    public void heal(GameUnit unit, int amount) {
        if (amount <= 0 || unit.isDead()) {
            return;
        }
        int oldHealth = unit.getCurrentHealth();
        unit.setCurrentHealth(Math.min(unit.getMaxHealth(), unit.getCurrentHealth() + amount));
        int actualHeal = unit.getCurrentHealth() - oldHealth;
        if (actualHeal > 0) {
            unit.setLastHpChangeReason(GSToGC.HPMPChangeReason.RecoverHurt);
            unit.notifyHealthRestored(actualHeal);
        }
    }
}
