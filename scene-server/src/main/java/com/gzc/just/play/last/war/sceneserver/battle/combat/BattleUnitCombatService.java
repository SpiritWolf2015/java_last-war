package com.gzc.just.play.last.war.sceneserver.battle.combat;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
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
@BattleScope
public class BattleUnitCombatService implements InBattleService, BattleCombatAccess {

    private final GameUnitNotifyService gameUnitNotifyService = new GameUnitNotifyService();

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();

    private final GameObjectService gameObjectService = new GameObjectService();

    private final BattleMathService battleMathService = new BattleMathService();

    private final AttributeService attributeService = new AttributeService();

    private final UnitCapabilityProvider capabilityProvider;

    @Inject
    public BattleUnitCombatService(UnitCapabilityProvider capabilityProvider) {
        this.capabilityProvider = java.util.Objects.requireNonNull(capabilityProvider,
            "capabilityProvider");
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitCombatService.class);

    /**
     * 进入回生动作 / 中间态，对齐迁移前 GameUnit.beginReliving。
     *
     * @param unit 目标单位
     * @param reliveEndTimeMillis 回生到期时间（毫秒），负值按 0 处理
     */
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        gameUnitTableDao.updateReliving(unit, true);
        gameUnitTableDao.updateReliveEndTimeMillis(unit, Math.max(0, reliveEndTimeMillis));
    }

    /**
     * 结束回生动作 / 中间态，对齐迁移前 GameUnit.endReliving。
     *
     * @param unit 目标单位
     */
    public void endReliving(GameUnit unit) {
        gameUnitTableDao.updateReliving(unit, false);
        gameUnitTableDao.updateReliveEndTimeMillis(unit, 0);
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

        float afterDefense = attributeService.calculateDamageReductionCxx(
            rawDamage,
            unit.getPhysicalDefense(),
            penetration,
            penetrationPercentPermille);

        // 兼容历史字段：全局伤害减免率（万分比）。
        // 注意：C++ ApplyHurt 里主要是“分类型 ReduceNum/ReducePercent”，全局字段仅作为 Java 侧保留扩展。
        int finalDamage = battleMathService.truncToInt(afterDefense);
        if (unit.getDamageReduceRate() > 0) {
            float r = Math.max(0f, 1.0f - (unit.getDamageReduceRate() / 10000.0f));
            finalDamage = battleMathService.truncToInt(finalDamage * r);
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
        gameUnitTableDao.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableDao.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableDao.updateLastHealthRecoverTime(unit, now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        gameUnitWriteDao.updateShieldState(unit, now);
        int absorbed = 0;
        if (gameUnitQueryService.getShieldValueRaw(unit) > 0) {
            absorbed = Math.min(gameUnitQueryService.getShieldValueRaw(unit), actualDamage);
            gameUnitTableDao.updateShieldValue(unit, gameUnitQueryService.getShieldValueRaw(unit) - absorbed);
            actualDamage -= absorbed;
            if (gameUnitQueryService.getShieldValueRaw(unit) <= 0) {
                gameUnitTableDao.updateShieldValue(unit, 0);
                gameUnitTableDao.updateShieldExpireTimeMillis(unit, 0);
            }
        }

        if (actualDamage <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", unit.getObjectId(),
                damage, absorbed, gameUnitQueryService.getShieldValueRaw(unit));
            return;
        }

        gameUnitTableDao.updateCurrentHealth(unit, unit.getCurrentHealth() - actualDamage);
        gameUnitTableDao.updateTotalDamageReceived(unit, unit.getTotalDamageReceived() + actualDamage);

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ChangeCurHP(..., SkillHurt, -value) 的默认口径。
        gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.SkillHurt);

        // 对齐 C++ CSSNPC::ChangeCurHP：NPC 在“被扣血但未死亡”时，会把 CurEnemyGUID 记为伤害来源。
        if (attacker != null && actualDamage > 0 && gameUnitQueryService.isNPC(unit) && unit.getCurrentHealth() > 0) {
            gameUnitWriteDao.setCurrentEnemyObjGuid(unit, attacker.getObjectId());
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", unit.getObjectId(),
            actualDamage, unit.getCurrentHealth(), absorbed);

        gameUnitQueryService.getBehaviorAccess(unit).recordDamageTakenForRobotAi(unit, actualDamage, attacker, now);
        gameUnitNotifyService.notifyDamageTaken(unit, actualDamage);

        boolean died = false;
        if (unit.getCurrentHealth() <= 0) {
            die(unit, attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", unit.getObjectId(), attacker.getObjectId());
            }
        }

        recordKillIfNeeded(unit, attacker, beforeHp, died);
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
        gameUnitTableDao.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableDao.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableDao.updateLastHealthRecoverTime(unit, now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        gameUnitWriteDao.updateShieldState(unit, now);
        int absorbed = 0;
        if (gameUnitQueryService.getShieldValueRaw(unit) > 0) {
            absorbed = Math.min(gameUnitQueryService.getShieldValueRaw(unit), remaining);
            gameUnitTableDao.updateShieldValue(unit, gameUnitQueryService.getShieldValueRaw(unit) - absorbed);
            remaining -= absorbed;
            if (gameUnitQueryService.getShieldValueRaw(unit) <= 0) {
                gameUnitTableDao.updateShieldValue(unit, 0);
                gameUnitTableDao.updateShieldExpireTimeMillis(unit, 0);
            }
        }

        if (remaining <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}", unit.getObjectId(),
                damage, absorbed, gameUnitQueryService.getShieldValueRaw(unit));
            return 0;
        }

        int appliedDamage = remaining;
        gameUnitTableDao.updateCurrentHealth(unit, unit.getCurrentHealth() - appliedDamage);

        boolean died = false;
        if (unit.getCurrentHealth() <= 0) {
            die(unit, attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", unit.getObjectId(), attacker.getObjectId());
            }
        }

        int afterHp = Math.max(0, unit.getCurrentHealth());
        int actualDamage = Math.max(0, beforeHp - afterHp);

        if (actualDamage > 0) {
            gameUnitTableDao.updateTotalDamageReceived(unit, unit.getTotalDamageReceived() + actualDamage);
        }

        // 对齐 C++ ApplyHurt：attacker.CurAtkGUID / victim.CurEnemyGUID 仅在有效扣血时更新。
        if (attacker != null && actualDamage > 0) {
            gameUnitWriteDao.setCurrentAttackerObjGuid(attacker, unit.getObjectId());
            gameUnitWriteDao.setCurrentEnemyObjGuid(unit, attacker.getObjectId());
        }

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ApplyHurt。
        if (actualDamage > 0) {
            if (normalAttack) {
                gameUnitTableDao.updateLastHpChangeReason(unit, critical
                    ? GSToGC.HPMPChangeReason.BloastHurt
                    : GSToGC.HPMPChangeReason.NormalHurt);
            } else {
                gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.SkillHurt);
            }
        }

        // 对齐 C++：暴击时额外广播 NotifyBlastHurt（用于客户端表现）。
        if (critical && actualDamage > 0) {
            BattleNotifyGateway s = gameUnitQueryService.getNotifyGateway(unit);
            if (s == null && attacker != null) {
                s = gameUnitQueryService.getNotifyGateway(attacker);
            }
            if (s != null) {
                s.notifyBlastHurt(unit.getObjectId(), actualDamage);
            }
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})", unit.getObjectId(),
            actualDamage, unit.getCurrentHealth(), absorbed);

        if (actualDamage > 0) {
            gameUnitQueryService.getBehaviorAccess(unit).recordDamageTakenForRobotAi(unit, actualDamage, attacker, now);
            gameUnitNotifyService.notifyDamageTaken(unit, actualDamage);
        }

        // 对齐 C++ 被动触发链（ApplyHurt 的末尾触发）。
        BattleEffectChainAccess session = attacker != null
            ? gameUnitQueryService.getEffectChain(attacker) : gameUnitQueryService.getEffectChain(unit);
        if (session == null) {
            session = gameUnitQueryService.getEffectChain(unit);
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

        recordKillIfNeeded(unit, attacker, beforeHp, died);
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
        gameUnitTableDao.updateCurrentHealth(unit, Math.min(unit.getMaxHealth(), unit.getCurrentHealth() + amount));
        int actualHeal = unit.getCurrentHealth() - oldHealth;
        if (actualHeal > 0) {
            gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
            gameUnitNotifyService.notifyHealthRestored(unit, actualHeal);
        }
    }

    /** 死亡（无击杀者），对齐迁移前 GameUnit.die()。 */
    public void die(GameUnit unit) {
        die(unit, null);
    }

    /**
     * 死亡（带击杀者），对齐迁移前 GameUnit.die(GameUnit)。
     * Hero.die 的 override 差异在末尾按类型复现，避免继续依赖继承多态。
     */
    public void die(GameUnit unit, GameUnit killer) {
        if (unit.isDead()) {
            return;
        }
        LOGGER.info("Unit {} died", unit.getObjectId());
        long now = System.currentTimeMillis();
        gameUnitQueryService.getMovementAccess(unit).stopMove(unit, false);
        gameUnitWriteDao.setTarget(unit, null);
        gameUnitTableDao.updateAlive(unit, false);
        gameUnitTableDao.updateDead(unit, true);
        gameUnitTableDao.updateDeathTime(unit, now);
        gameUnitTableDao.updateCurrentHealth(unit, 0);
        gameUnitTableDao.updateDeathCount(unit, unit.getDeathCount() + 1);
        gameUnitWriteDao.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteDao.setCurrentEnemyObjGuid(unit, 0);
        gameUnitQueryService.getBehaviorAccess(unit).clearSkillSyncState(unit);
        clearShield(unit);
        gameUnitWriteDao.setUnderControl(unit, false);
        gameUnitWriteDao.setStunned(unit, false, 0);
        gameUnitWriteDao.setSilenced(unit, false, 0);
        gameUnitWriteDao.setRooted(unit, false, 0);
        gameUnitWriteDao.setBlinded(unit, false, 0);
        gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.NormalHurt);
        gameUnitNotifyService.notifyDead(unit, killer);
        if (unit instanceof Hero hero) {
            gameUnitQueryService.getBehaviorAccess(hero).resetKillStreak(hero);
        }
    }

    /** 复活（按最大生命百分比），对齐迁移前 GameUnit.revive(int)。 */
    public void revive(GameUnit unit, int healthPercent) {
        if (!unit.isDead()) {
            return;
        }
        LOGGER.info("Unit {} revived", unit.getObjectId());
        gameUnitQueryService.getMovementAccess(unit).stopMove(unit, false);
        gameUnitWriteDao.setTarget(unit, null);
        clearShield(unit);
        gameUnitTableDao.updateAlive(unit, true);
        gameUnitTableDao.updateDead(unit, false);
        gameUnitTableDao.updateDeathTime(unit, 0);
        gameUnitWriteDao.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteDao.setCurrentEnemyObjGuid(unit, 0);
        gameUnitQueryService.getBehaviorAccess(unit).clearSkillSyncState(unit);
        gameUnitWriteDao.setUnderControl(unit, false);
        gameUnitWriteDao.setStunned(unit, false, 0);
        gameUnitWriteDao.setSilenced(unit, false, 0);
        gameUnitWriteDao.setRooted(unit, false, 0);
        gameUnitWriteDao.setBlinded(unit, false, 0);
        gameUnitTableDao.updateCurrentHealth(unit, Math.max(1, (int) (unit.getMaxHealth() * healthPercent / 100.0)));
        gameUnitTableDao.updateCurrentMana(unit, unit.getMaxMana());
        resetPositionAfterRevive(unit);
        gameUnitTableDao.updateReliving(unit, false);
        gameUnitTableDao.updateReliveEndTimeMillis(unit, 0);
        gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitTableDao.updateLastMpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitNotifyService.notifyRevived(unit);
    }

    /** 复活到指定 HP/MP，对齐迁移前 GameUnit.reviveTo(int, int)。 */
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        if (!unit.isDead()) {
            return;
        }
        LOGGER.info("Unit {} revived (specified value)", unit.getObjectId());
        gameUnitQueryService.getMovementAccess(unit).stopMove(unit, false);
        gameUnitWriteDao.setTarget(unit, null);
        clearShield(unit);
        gameUnitTableDao.updateAlive(unit, true);
        gameUnitTableDao.updateDead(unit, false);
        gameUnitTableDao.updateDeathTime(unit, 0);
        gameUnitWriteDao.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteDao.setCurrentEnemyObjGuid(unit, 0);
        gameUnitQueryService.getBehaviorAccess(unit).clearSkillSyncState(unit);
        gameUnitWriteDao.setUnderControl(unit, false);
        gameUnitWriteDao.setStunned(unit, false, 0);
        gameUnitWriteDao.setSilenced(unit, false, 0);
        gameUnitWriteDao.setRooted(unit, false, 0);
        gameUnitWriteDao.setBlinded(unit, false, 0);
        gameUnitTableDao.updateCurrentHealth(unit, Math.max(1, Math.min(unit.getMaxHealth(), targetHp)));
        gameUnitTableDao.updateCurrentMana(unit, Math.max(0, Math.min(unit.getMaxMana(), targetMp)));
        resetPositionAfterRevive(unit);
        gameUnitTableDao.updateReliving(unit, false);
        gameUnitTableDao.updateReliveEndTimeMillis(unit, 0);
        gameUnitTableDao.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitTableDao.updateLastMpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitNotifyService.notifyRevived(unit);
    }

    /** 复活后修正落点，对齐 C++ ResetPos（session 为空的 standalone 单位跳过）。 */
    private void resetPositionAfterRevive(GameUnit unit) {
        BattleUnitSpaceLookup session = gameUnitQueryService.getUnitSpace(unit);
        if (session == null) {
            return;
        }
        Position desired = gameObjectService.getPosition(unit);
        Position fixed = session.resetPos(desired, unit.getObjectId(), true, true, 8);
        if (fixed != null) {
            gameObjectService.setPosition(unit, fixed);
        }
    }

    /**
     * 死亡状态检查：复现迁移前 Hero / NPC 各自 override 的 checkDeadState 模板方法。
     * 由 GameUnit.onHeartBeat 经窄接口分发，避免继续依赖 protected abstract 多态。
     */
    public void checkDeadState(GameUnit unit) {
        if (unit instanceof Hero hero) {
            checkHeroDeadState(hero);
        } else if (unit instanceof NPC npc) {
            checkNpcDeadState(npc);
        } else if (unit.getCurrentHealth() <= 0 && !unit.isDead()) {
            die(unit);
        }
    }

    private void checkHeroDeadState(Hero hero) {
        if (!hero.isDead()) {
            if (hero.getCurrentHealth() <= 0) {
                die(hero);
            }
            return;
        }
        if (!hero.isReliving()) {
            BattleLifecycleAccess session = capabilityProvider.getLifecycle(hero);
            if (session != null) {
                session.beginReliving(hero, hero.getDeathTime() + hero.getReliveTimeMillis());
            }
            return;
        }
        if (System.currentTimeMillis() >= hero.getReliveEndTimeMillis()) {
            BattleLifecycleAccess session = capabilityProvider.getLifecycle(hero);
            if (session != null) {
                session.rebornHero(hero.getObjectId());
            }
        }
    }

    private void checkNpcDeadState(NPC npc) {
        if (npc.getCurrentHealth() <= 0 && !npc.isDead()) {
            die(npc);
            gameUnitQueryService.getBehaviorAccess(npc).onDeath(npc);
        }
    }

    /** 清空护盾，对齐迁移前 GameUnit.clearShield()。 */
    public void clearShield(GameUnit unit) {
        gameUnitTableDao.updateShieldValue(unit, 0);
        gameUnitTableDao.updateShieldExpireTimeMillis(unit, 0);
    }

    /** 施加护盾，对齐迁移前 GameUnit.applyShield(int, long, long, boolean)。 */
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis,
        long durationMillis, boolean stackable) {
        if (!unit.isAlive() || unit.isDead()) {
            return;
        }
        if (amount <= 0) {
            return;
        }
        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();
        long expireAt = (durationMillis > 0) ? (now + durationMillis) : Long.MAX_VALUE;
        gameUnitWriteDao.updateShieldState(unit, now);
        if (gameUnitQueryService.getShieldValueRaw(unit) <= 0) {
            gameUnitTableDao.updateShieldValue(unit, amount);
            gameUnitTableDao.updateShieldExpireTimeMillis(unit, expireAt);
            return;
        }
        if (stackable) {
            gameUnitTableDao.updateShieldValue(unit, gameUnitQueryService.getShieldValueRaw(unit) + amount);
            gameUnitTableDao.updateShieldExpireTimeMillis(unit, Math.max(unit.getShieldExpireTimeMillis(), expireAt));
        } else {
            gameUnitTableDao.updateShieldValue(unit, Math.max(gameUnitQueryService.getShieldValueRaw(unit), amount));
            gameUnitTableDao.updateShieldExpireTimeMillis(unit, Math.max(unit.getShieldExpireTimeMillis(), expireAt));
        }
    }

    /** 恢复生命（默认 reason），对齐迁移前 GameUnit.restoreHealth(int)。 */
    public void restoreHealth(GameUnit unit, int amount) {
        restoreHealth(unit, amount, GSToGC.HPMPChangeReason.RecoverHurt);
    }

    /** 恢复生命并指定 reason，对齐迁移前 GameUnit.restoreHealth(int, HPMPChangeReason)。 */
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (!unit.isAlive() || unit.isDead()) {
            return;
        }
        if (amount <= 0) {
            return;
        }
        int oldHealth = unit.getCurrentHealth();
        gameUnitTableDao.updateCurrentHealth(unit, Math.min(unit.getCurrentHealth() + amount, unit.getMaxHealth()));
        int actualRestore = unit.getCurrentHealth() - oldHealth;
        if (actualRestore > 0) {
            gameUnitTableDao.updateLastHpChangeReason(unit,
                reason != null ? reason : GSToGC.HPMPChangeReason.RecoverHurt);
            LOGGER.debug("Unit {} restored {} HP, current HP {}", unit.getObjectId(), actualRestore,
                unit.getCurrentHealth());
            gameUnitNotifyService.notifyHealthRestored(unit, actualRestore);
        }
    }

    /** 扣除生命但不走受击被动链，对齐迁移前 GameUnit.consumeHealth(int, HPMPChangeReason)。 */
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (!unit.isAlive() || unit.isDead()) {
            return false;
        }
        if (amount <= 0) {
            return true;
        }
        if (unit.getCurrentHealth() < amount) {
            return false;
        }
        long now = System.currentTimeMillis();
        gameUnitTableDao.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableDao.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableDao.updateLastHealthRecoverTime(unit, now);
        gameUnitTableDao.updateCurrentHealth(unit, unit.getCurrentHealth() - amount);
        gameUnitTableDao.updateLastHpChangeReason(unit, reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume);
        gameUnitNotifyService.notifyDamageTaken(unit, amount);
        if (unit.getCurrentHealth() <= 0) {
            die(unit);
        }
        return true;
    }

    /** 恢复 / 消耗魔力，对齐迁移前 GameUnit.restoreMana(int)。 */
    public void restoreMana(GameUnit unit, int amount) {
        if (!unit.isAlive() || unit.isDead()) {
            return;
        }
        if (amount == 0) {
            return;
        }
        int oldMana = unit.getCurrentMana();
        if (amount < 0) {
            long now = System.currentTimeMillis();
            gameUnitTableDao.updateLastManaConsumeTimeMillis(unit, now);
            gameUnitTableDao.updateManaRecoverAccumulator(unit, 0);
            gameUnitTableDao.updateLastManaRecoverTime(unit, now);
        }
        int next = unit.getCurrentMana() + amount;
        if (next < 0) {
            next = 0;
        } else if (next > unit.getMaxMana()) {
            next = unit.getMaxMana();
        }
        gameUnitTableDao.updateCurrentMana(unit, next);
        int delta = unit.getCurrentMana() - oldMana;
        if (delta != 0) {
            gameUnitTableDao.updateLastMpChangeReason(unit, amount < 0
                ? GSToGC.HPMPChangeReason.SkillConsume
                : GSToGC.HPMPChangeReason.RecoverHurt);
            LOGGER.debug("Unit {} mana changed by {}, current mana {}", unit.getObjectId(), delta,
                unit.getCurrentMana());
            gameUnitNotifyService.notifyManaRestored(unit, delta);
        }
    }

    /**
     * 修改属性值，对齐迁移前 GameUnit.modifyAttribute(AttributeType, double)。
     *
     * @param unit 目标单位
     * @param type 属性类型
     * @param delta 变化量
     */
    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        if (type == null) {
            return;
        }
        if (type == AttributeType.ATTACK) {
            gameUnitTableDao.updateAttack(unit, unit.getAttack() + delta);
        } else if (type == AttributeType.DEFENSE) {
            gameUnitTableDao.updateDefense(unit, unit.getDefense() + delta);
        } else if (type == AttributeType.SPEED) {
            gameUnitWriteDao.setSpeed(unit, gameUnitQueryService.getSpeed(unit) + delta);
        } else if (type == AttributeType.MAX_HEALTH) {
            gameUnitTableDao.updateMaxHealth(unit, Math.max(1, (int) (unit.getMaxHealth() + delta)));
            if (unit.getCurrentHealth() > unit.getMaxHealth()) {
                gameUnitTableDao.updateCurrentHealth(unit, unit.getMaxHealth());
            }
        } else if (type == AttributeType.CURRENT_HEALTH) {
            gameUnitTableDao.updateCurrentHealth(unit, Math.max(0,
                Math.min(unit.getMaxHealth(), (int) (unit.getCurrentHealth() + delta))));
        } else if (type == AttributeType.HEALTH_RECOVER_RATE) {
            gameUnitTableDao.updateHealthRecoverRate(unit, Math.max(0, unit.getHealthRecoverRate() + delta));
        } else if (type == AttributeType.HEALTH_RECOVER_DELAY) {
            gameUnitWriteDao.setHealthRecoverDelay(unit, Math.max(0, unit.getHealthRecoverDelay() + (long) delta));
        } else if (type == AttributeType.MAX_MANA) {
            gameUnitTableDao.updateMaxMana(unit, Math.max(0, (int) (unit.getMaxMana() + delta)));
            if (unit.getCurrentMana() > unit.getMaxMana()) {
                gameUnitTableDao.updateCurrentMana(unit, unit.getMaxMana());
            }
        } else if (type == AttributeType.CURRENT_MANA) {
            gameUnitTableDao.updateCurrentMana(unit, Math.max(0,
                Math.min(unit.getMaxMana(), (int) (unit.getCurrentMana() + delta))));
        } else if (type == AttributeType.MANA_RECOVER_RATE) {
            gameUnitTableDao.updateManaRecoverRate(unit, Math.max(0, unit.getManaRecoverRate() + delta));
        } else if (type == AttributeType.MANA_RECOVER_DELAY) {
            gameUnitWriteDao.setManaRecoverDelay(unit, Math.max(0, unit.getManaRecoverDelay() + (long) delta));
        } else if (type == AttributeType.CRITICAL_RATE) {
            gameUnitWriteDao.setCriticalRate(unit, Math.max(0, Math.min(1, unit.getCriticalRate() + delta)));
        } else if (type == AttributeType.CRITICAL_DAMAGE) {
            gameUnitWriteDao.setCritDamage(unit, Math.max(0, Math.min(100000, unit.getCritDamage() + (int) delta)));
        } else if (type == AttributeType.DODGE_RATE) {
            gameUnitTableDao.updateDodgeRate(unit, Math.max(0, Math.min(10000, unit.getDodgeRate() + (int) delta)));
        } else if (type == AttributeType.DAMAGE_REDUCE_RATE) {
            gameUnitWriteDao.setDamageReduceRate(unit, Math.max(0,
                Math.min(10000, unit.getDamageReduceRate() + (int) delta)));
        } else if (type == AttributeType.ARMOR_PENETRATION) {
            gameUnitWriteDao.setArmorPenetration(unit, Math.max(0, unit.getArmorPenetration() + (int) delta));
        } else if (type == AttributeType.GOLD) {
            LOGGER.warn("Attempted to modify gold attribute in GameUnit, but it is not managed by this class");
        }
    }

    /** 属性增减：以下 12 个方法对齐迁移前 GameUnit 的同名方法。 */
    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        gameUnitTableDao.updatePhysicalAttack(unit, unit.getPhysicalAttack() + value);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        gameUnitTableDao.updatePhysicalAttack(unit, Math.round(unit.getPhysicalAttack() * multiplier));
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        gameUnitTableDao.updateMagicAttack(unit, unit.getMagicAttack() + value);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        gameUnitTableDao.updateMagicAttack(unit, Math.round(unit.getMagicAttack() * multiplier));
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        gameUnitTableDao.updatePhysicalDefense(unit, unit.getPhysicalDefense() + value);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        gameUnitTableDao.updatePhysicalDefense(unit, Math.round(unit.getPhysicalDefense() * multiplier));
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        gameUnitTableDao.updateMagicDefense(unit, unit.getMagicDefense() + value);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        gameUnitTableDao.updateMagicDefense(unit, Math.round(unit.getMagicDefense() * multiplier));
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        gameUnitWriteDao.setMoveSpeed(unit, gameUnitQueryService.getMoveSpeed(unit) + value);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        gameUnitWriteDao.setMoveSpeed(unit, gameUnitQueryService.getMoveSpeed(unit) * multiplier);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        int oldAttackSpeed = unit.getAttackSpeed();
        int newAttackSpeed = oldAttackSpeed + value;
        gameUnitTableDao.updateAttackSpeed(unit, newAttackSpeed);
        notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        int oldAttackSpeed = unit.getAttackSpeed();
        int newAttackSpeed = Math.round(oldAttackSpeed * multiplier);
        gameUnitTableDao.updateAttackSpeed(unit, newAttackSpeed);
        notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    /** CP 变更：对齐迁移前 GameUnit.changePersonalCp / changeTeamCp。 */
    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        int next = unit.getPersonalCp() + delta;
        if (next < 0) {
            return false;
        }
        gameUnitWriteDao.setPersonalCp(unit, next);
        return true;
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        int next = unit.getTeamCp() + delta;
        if (next < 0) {
            return false;
        }
        gameUnitWriteDao.setTeamCp(unit, next);
        return true;
    }

    /** 加入击杀统计，对齐迁移前 GameUnit.addKill(GameUnit)。 */
    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        gameUnitTableDao.updateKillCount(unit, unit.getKillCount() + 1);
        LOGGER.debug("Unit {} killed {}, total kills: {}", unit.getObjectId(), victim.getObjectId(),
            unit.getKillCount());
        gameUnitNotifyService.notifyKillAchieved(unit, victim);
    }

    /** 记录击杀，对齐迁移前 GameUnit.recordKillIfNeeded。 */
    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        if (!died || beforeHp <= 0 || attacker == null || attacker == unit) {
            return;
        }
        addKill(attacker, unit);
    }

    /** 攻速变更通知，对齐迁移前 GameUnit.notifyAttackSpeedChanged。 */
    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        if (oldAttackSpeed == newAttackSpeed) {
            return;
        }
        BattleUnitLookup lookup = gameUnitQueryService.getUnitLookup(unit);
        BattleIdentityAccess identity = gameUnitQueryService.getIdentity(unit);
        if (lookup == null || identity == null) {
            return;
        }
        com.gzc.just.play.last.war.sceneserver.skill.SkillManager skillManager =
            lookup.getSkillManager(unit.getObjectId());
        if (skillManager == null) {
            return;
        }
        long currentTime = identity.getCurrentBattleTimeMillis();
        if (currentTime <= 0L) {
            currentTime = System.currentTimeMillis();
        }
        skillManager.onOwnerAttackSpeedChanged(oldAttackSpeed, newAttackSpeed, currentTime);
    }

    /** 生命值自动恢复，对齐迁移前 GameUnit.recoverHealth，叠加 C++ CheckRecover 泉水加成。 */
    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        if (unit.getCurrentHealth() >= unit.getMaxHealth()
            || unit.getHealthRecoverRate() <= 0 || deltaTime <= 0) {
            return;
        }
        boolean inSpring = isHeroInSpring(unit);
        // 对齐 C++ SSGameUnit.cpp:107-174：CheckRecover 无受伤延迟门禁，泉水中立即恢复
        if (!inSpring && unit.getHealthRecoverDelay() > 0 && unit.getLastDamageTakenTimeMillis() > 0
            && currentTime - unit.getLastDamageTakenTimeMillis() < unit.getHealthRecoverDelay()) {
            return;
        }
        double recoverRate = unit.getHealthRecoverRate();
        if (inSpring) {
            // 对齐 C++ SSGameUnit.cpp:136：MaxHP * 20 / 100.0f，每秒额外补 20% 最大生命
            recoverRate += unit.getMaxHealth() * BattleSystemConsts.SPRING_RECOVER_RATIO;
        }
        double accumulator = unit.getHealthRecoverAccumulator()
            + recoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) accumulator;
        if (recoverAmount > 0) {
            restoreHealth(unit, recoverAmount);
            accumulator -= recoverAmount;
            gameUnitTableDao.updateLastHealthRecoverTime(unit, currentTime);
        }
        gameUnitTableDao.updateHealthRecoverAccumulator(unit, accumulator);
    }

    /** 魔力自动恢复，对齐迁移前 GameUnit.recoverMana，叠加 C++ CheckRecover 泉水加成。 */
    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        if (unit.getCurrentMana() >= unit.getMaxMana()
            || unit.getManaRecoverRate() <= 0 || deltaTime <= 0) {
            return;
        }
        boolean inSpring = isHeroInSpring(unit);
        // 对齐 C++ SSGameUnit.cpp:107-174：CheckRecover 无法力消耗延迟门禁，泉水中立即恢复
        if (!inSpring && unit.getManaRecoverDelay() > 0 && unit.getLastManaConsumeTimeMillis() > 0
            && currentTime - unit.getLastManaConsumeTimeMillis() < unit.getManaRecoverDelay()) {
            return;
        }
        double recoverRate = unit.getManaRecoverRate();
        if (inSpring) {
            // 对齐 C++ SSGameUnit.cpp:162：MaxMP * 20 / 100.0f，每秒额外补 20% 最大法力
            recoverRate += unit.getMaxMana() * BattleSystemConsts.SPRING_RECOVER_RATIO;
        }
        double accumulator = unit.getManaRecoverAccumulator()
            + recoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) accumulator;
        if (recoverAmount > 0) {
            restoreMana(unit, recoverAmount);
            accumulator -= recoverAmount;
            gameUnitTableDao.updateLastManaRecoverTime(unit, currentTime);
        }
        gameUnitTableDao.updateManaRecoverAccumulator(unit, accumulator);
    }

    /** 战斗心跳，对齐迁移前 GameUnit.heartBeat。 */
    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        if (gameUnitQueryService.getBuffManager(unit) != null) {
            gameUnitQueryService.getBuffManager(unit).heartBeat(currentTime, tickSpan);
        }
        gameUnitWriteDao.updateShieldState(unit, currentTime);
        updateControlStates(unit, currentTime);
    }

    /** 控制状态刷新，对齐迁移前 GameUnit.updateControlStates。 */
    private void updateControlStates(GameUnit unit, long currentTime) {
        if (unit.isStunned() && currentTime >= unit.getStunEndTime()) {
            gameUnitWriteDao.setStunned(unit, false, 0L);
        }
        if (unit.isSilenced() && currentTime >= unit.getSilenceEndTime()) {
            gameUnitWriteDao.setSilenced(unit, false, 0L);
        }
        if (unit.isRooted() && currentTime >= unit.getRootEndTime()) {
            gameUnitWriteDao.setRooted(unit, false, 0L);
        }
        if (unit.isBlinded() && currentTime >= unit.getBlindEndTime()) {
            gameUnitWriteDao.setBlinded(unit, false, 0L);
        }
        if (unit.isDisarmed() && currentTime >= unit.getDisarmEndTime()) {
            gameUnitWriteDao.setDisarmed(unit, false, 0L);
        }
        if (gameUnitQueryService.isMoving(unit) && gameUnitQueryService.getMoveMode(unit) != MoveMode.FORCE) {
            if (gameUnitQueryService.isUnderControl(unit) || unit.isStunned() || unit.isRooted()) {
                gameUnitQueryService.getMovementAccess(unit).stopMove(unit, false);
            }
        }
    }

    /** 初始化单位生命周期状态，按类型分发（迁移前 GameObject.initialize 链，见 D16）。 */
    @Override
    public void initialize(GameUnit unit) {
        LOGGER.info("Initialized GameUnit: {}", unit.getObjectId());
        gameUnitTableDao.updateAlive(unit, true);
        gameUnitTableDao.updateDead(unit, false);
        gameUnitTableDao.updateCurrentHealth(unit, unit.getMaxHealth());
        gameUnitTableDao.updateCurrentMana(unit, unit.getMaxMana());
        gameUnitQueryService.getBehaviorAccess(unit).activate(unit);
        if (unit instanceof Hero hero) {
            LOGGER.info("Initialized Hero: userId={}, heroId={}, heroName={}, nickname={}",
                hero.getUserId(), hero.getHeroTypeId(), hero.getHeroName(), hero.getNickname());
        } else if (unit instanceof NPC npc) {
            LOGGER.info("Initialized NPC: npcId={}, npcName={}, camp={}",
                npc.getNpcTypeId(), npc.getNpcName(), npc.getCamp());
        }
    }

    /** 销毁单位生命周期状态，按类型分发（迁移前 GameObject.destroy 链，见 D16）。 */
    @Override
    public void destroy(GameUnit unit) {
        if (unit instanceof Hero hero) {
            LOGGER.info("Destroyed Hero: userId={}, heroId={}", hero.getUserId(), hero.getHeroTypeId());
        } else if (unit instanceof NPC npc) {
            LOGGER.info("Destroyed NPC: npcId={}, npcName={}", npc.getNpcTypeId(), npc.getNpcName());
        }
        LOGGER.info("Destroyed GameUnit: {}", unit.getObjectId());
        gameUnitTableDao.updateAlive(unit, false);
        gameUnitTableDao.updateDead(unit, true);
        unit.getListeners().clear();
        gameUnitQueryService.getBehaviorAccess(unit).deactivate(unit);
    }

    /** 单位心跳钩子，按类型分发（迁移前 GameObject.onHeartBeat 链，见 D16）。 */
    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        if (unit instanceof Hero hero) {
            if (!hero.isAlive() || hero.isOffline()) {
                checkDeadState(unit);
                return;
            }
            heartbeatCommon(unit, currentTime, deltaTime);
            return;
        }
        if (unit instanceof NPC npc) {
            if (!npc.isAlive()) {
                return;
            }
            heartbeatCommon(unit, currentTime, deltaTime);
            AiBehaviorAccess ai = gameUnitQueryService.getAiController(npc);
            if (ai != null) {
                try {
                    int tickSpan = (deltaTime > Integer.MAX_VALUE) ? Integer.MAX_VALUE
                        : (int) Math.max(0, deltaTime);
                    ai.heartBeat(currentTime, tickSpan);
                } catch (Exception e) {
                    LOGGER.debug("NPC AiBehaviorService heartbeat failed: unit={}", npc.getObjectId(), e);
                }
            }
            return;
        }
        heartbeatCommon(unit, currentTime, deltaTime);
    }

    /**
     * 判定单位是否处于泉水（出生点）范围，对齐 C++ CSSGameUnit::CheckRecover 的
     * `GetCurPos().CanWatch(500, GetHeroBornPos())`（SSGameUnit.cpp:134-137）。
     */
    private boolean isHeroInSpring(GameUnit unit) {
        if (!(unit instanceof Hero hero) || !hero.isBornPosInitialized()) {
            return false;
        }
        double dx = unit.getPosX() - hero.getBornX();
        double dz = unit.getPosZ() - hero.getBornZ();
        double radius = BattleSystemConsts.SPRING_RECOVER_RADIUS;
        // 对齐 C++ Vector3D.h:49-55：XZ 平面平方距离严格小于半径平方，忽略 Y 轴
        return dx * dx + dz * dz < radius * radius;
    }

    /** 通用心跳：恢复 / 移动 / 死亡检查，对齐迁移前 GameUnit.onHeartBeat。 */
    private void heartbeatCommon(GameUnit unit, long currentTime, long deltaTime) {
        if (!unit.isAlive()) {
            checkDeadState(unit);
            return;
        }
        recoverHealth(unit, currentTime, deltaTime);
        recoverMana(unit, currentTime, deltaTime);
        if (gameUnitQueryService.getMovement(unit).moving) {
            gameUnitQueryService.getMovementAccess(unit).updateMove(unit, currentTime, deltaTime);
        }
        checkDeadState(unit);
    }
}
