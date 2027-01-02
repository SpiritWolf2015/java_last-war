package com.gzc.just.play.last.war.sceneserver.process;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitNotifyAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;

/**
 * 战斗单位逻辑服务：承接从 GameUnit 贫血化迁出的状态变更逻辑。
 *
 * <p>当前承载复活状态计时（3c）与伤害 / 治疗计算链（3a）；死亡复活多态链按 3b 子批迁入。
 * 无状态，由本场 BattleSession 持有，调用方经 BattleLifecycleAccess / BattleCombatAccess
 * 窄接口访问，不提供跨战斗的全局反查入口。方法体与迁移前 GameUnit 的实现逐句对齐，
 * 仅把隐式 this 换成显式 unit，确保战斗语义、数值与 C++ 对齐结论不变。
 */
@BattleScope
public class BattleUnitCombatService implements ProcessService, ProcessUnitCombatAccess {

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final BattleMathService battleMathService;

    /** 场景对象读写窄接口，由编译期图注入。 */
    private final GameObjectAccess gameObjectAccess;

    /** 单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态具名更新窄接口，由编译期图注入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 属性计算纯函数服务，由编译期图注入。 */
    private final AttributeService attributeService;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** Hero pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessHeroQueryDao processHeroQueryDao;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    /** 战斗内 pojo 只读查询窄接口，由编译期图注入。 */
    private final BattlePojoAccess battlePojoAccess;

    /** 单位事件通知窄接口，由编译期图注入本场实现。 */
    private final GameUnitNotifyAccess gameUnitNotifyAccess;

    private final ProcessNpcQueryDao processNpcQueryDao;

    private final UnitCapabilityProviderAccess capabilityProvider;

    /** 本场行为能力域 service，由图注入，供无 session 单位的同族路由回退。 */
    private final BattleUnitBehaviorService behaviorService;

    /** 本场移动能力域 service，由图注入，供无 session 单位的同族路由回退。 */
    private final BattleUnitMovementService movementService;

    @Inject
    public BattleUnitCombatService(UnitCapabilityProviderAccess capabilityProvider,
        BattleUnitBehaviorService behaviorService, BattleUnitMovementService movementService,
        ProcessNpcQueryDao processNpcQueryDao,
        GameUnitNotifyAccess gameUnitNotifyAccess,
        BattlePojoAccess battlePojoAccess, ProcessGameUnitQueryDao processGameUnitQueryDao,
        ProcessHeroQueryDao processHeroQueryDao,
        GameUnitQueryAccess gameUnitQueryAccess,
        AttributeService attributeService, GameUnitTableAccess gameUnitTableAccess,
        GameUnitWriteAccess gameUnitWriteAccess, GameObjectAccess gameObjectAccess,
        BattleMathService battleMathService) {
        this.battleMathService = battleMathService;
        this.gameObjectAccess = gameObjectAccess;
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.attributeService = attributeService;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.processHeroQueryDao = processHeroQueryDao;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.battlePojoAccess = battlePojoAccess;
        this.gameUnitNotifyAccess = gameUnitNotifyAccess;
        this.capabilityProvider = java.util.Objects.requireNonNull(capabilityProvider,
            "capabilityProvider");
        this.behaviorService = behaviorService;
        this.movementService = movementService;
        this.processNpcQueryDao = processNpcQueryDao;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitCombatService.class);

    /**
     * 进入回生动作 / 中间态，对齐迁移前 GameUnit.beginReliving。
     *
     * @param unit 目标单位
     * @param reliveEndTimeMillis 回生到期时间（毫秒），负值按 0 处理
     */
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        gameUnitTableAccess.updateReliving(unit, true);
        gameUnitTableAccess.updateReliveEndTimeMillis(unit, Math.max(0, reliveEndTimeMillis));
    }

    /**
     * 结束回生动作 / 中间态，对齐迁移前 GameUnit.endReliving。
     *
     * @param unit 目标单位
     */
    public void endReliving(GameUnit unit) {
        gameUnitTableAccess.updateReliving(unit, false);
        gameUnitTableAccess.updateReliveEndTimeMillis(unit, 0);
    }

    /** 受到伤害（无攻击者），对齐迁移前 GameUnit.takeDamage(int)。 */
    public void takeDamage(GameUnit unit, int damage) {
        takeDamage(unit, damage, null);
    }

    /** 受到伤害（带攻击者），对齐迁移前 GameUnit.takeDamage(int, GameUnit)。 */
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }

        int rawDamage = Math.max(0, damage);
        if (rawDamage <= 0) {
            return;
        }

        // 统一“原始伤害 -> 护甲穿透 -> 防御减伤”链路：对齐 C++ ApplyHurt 的 defFactor 曲线。
        int penetration = (attacker != null) ? processGameUnitQueryDao.queryArmorPenetration(attacker) : 0;
        int penetrationPercentPermille =
            (attacker != null) ? processGameUnitQueryDao.queryArmorPenetrationPercentPermille(attacker) : 0;

        float afterDefense = attributeService.calculateDamageReductionCxx(
            rawDamage,
            processGameUnitQueryDao.queryPhysicalDefense(unit),
            penetration,
            penetrationPercentPermille);

        // 兼容历史字段：全局伤害减免率（万分比）。
        // 注意：C++ ApplyHurt 里主要是“分类型 ReduceNum/ReducePercent”，全局字段仅作为 Java 侧保留扩展。
        int finalDamage = battleMathService.truncToInt(afterDefense);
        if (processGameUnitQueryDao.queryDamageReduceRate(unit) > 0) {
            float r = Math.max(0f, 1.0f - (processGameUnitQueryDao.queryDamageReduceRate(unit) / 10000.0f));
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
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        if (damage <= 0) {
            return;
        }

        int actualDamage = damage;
        int beforeHp = processGameUnitQueryDao.queryCurrentHealth(unit);
        long now = System.currentTimeMillis();
        gameUnitTableAccess.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableAccess.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableAccess.updateLastHealthRecoverTime(unit, now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        gameUnitWriteAccess.updateShieldState(unit, now);
        int absorbed = 0;
        if (processGameUnitQueryDao.queryShieldValue(unit) > 0) {
            absorbed = Math.min(processGameUnitQueryDao.queryShieldValue(unit), actualDamage);
            gameUnitTableAccess.updateShieldValue(unit, processGameUnitQueryDao.queryShieldValue(unit) - absorbed);
            actualDamage -= absorbed;
            if (processGameUnitQueryDao.queryShieldValue(unit) <= 0) {
                gameUnitTableAccess.updateShieldValue(unit, 0);
                gameUnitTableAccess.updateShieldExpireTimeMillis(unit, 0);
            }
        }

        if (actualDamage <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}",
                processGameUnitQueryDao.queryObjectId(unit),
                damage, absorbed, processGameUnitQueryDao.queryShieldValue(unit));
            return;
        }

        gameUnitTableAccess.updateCurrentHealth(unit, processGameUnitQueryDao.queryCurrentHealth(unit) - actualDamage);
        gameUnitTableAccess.updateTotalDamageReceived(unit,
            processGameUnitQueryDao.queryTotalDamageReceived(unit) + actualDamage);

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ChangeCurHP(..., SkillHurt, -value) 的默认口径。
        gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.SkillHurt);

        // 对齐 C++ CSSNPC::ChangeCurHP：NPC 在“被扣血但未死亡”时，会把 CurEnemyGUID 记为伤害来源。
        if (attacker != null && actualDamage > 0 && gameUnitQueryAccess.isNPC(unit)
            && processGameUnitQueryDao.queryCurrentHealth(unit) > 0) {
            gameUnitWriteAccess.setCurrentEnemyObjGuid(unit, processGameUnitQueryDao.queryObjectId(attacker));
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})",
            processGameUnitQueryDao.queryObjectId(unit),
            actualDamage, processGameUnitQueryDao.queryCurrentHealth(unit), absorbed);

        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService)
            .recordDamageTakenForRobotAi(unit, actualDamage, attacker, now);
        gameUnitNotifyAccess.notifyDamageTaken(unit, actualDamage);

        boolean died = false;
        if (processGameUnitQueryDao.queryCurrentHealth(unit) <= 0) {
            die(unit, attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", processGameUnitQueryDao.queryObjectId(unit),
                    processGameUnitQueryDao.queryObjectId(attacker));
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

        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return 0;
        }
        if (damage <= 0) {
            return 0;
        }

        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();
        int beforeHp = processGameUnitQueryDao.queryCurrentHealth(unit);
        int remaining = damage;
        gameUnitTableAccess.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableAccess.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableAccess.updateLastHealthRecoverTime(unit, now);

        // 护盾吸收：先扣护盾，再扣血（对齐 C++ 吸收/护盾类语义的最小闭环）。
        gameUnitWriteAccess.updateShieldState(unit, now);
        int absorbed = 0;
        if (processGameUnitQueryDao.queryShieldValue(unit) > 0) {
            absorbed = Math.min(processGameUnitQueryDao.queryShieldValue(unit), remaining);
            gameUnitTableAccess.updateShieldValue(unit, processGameUnitQueryDao.queryShieldValue(unit) - absorbed);
            remaining -= absorbed;
            if (processGameUnitQueryDao.queryShieldValue(unit) <= 0) {
                gameUnitTableAccess.updateShieldValue(unit, 0);
                gameUnitTableAccess.updateShieldExpireTimeMillis(unit, 0);
            }
        }

        if (remaining <= 0) {
            // 伤害被护盾完全吸收：不扣血，但仍视为“受到攻击”，会触发恢复延迟。
            LOGGER.debug("Unit {} took damage {}, shield absorbed {}, current shield {}",
                processGameUnitQueryDao.queryObjectId(unit),
                damage, absorbed, processGameUnitQueryDao.queryShieldValue(unit));
            return 0;
        }

        int appliedDamage = remaining;
        gameUnitTableAccess.updateCurrentHealth(unit, processGameUnitQueryDao.queryCurrentHealth(unit) - appliedDamage);

        boolean died = false;
        if (processGameUnitQueryDao.queryCurrentHealth(unit) <= 0) {
            die(unit, attacker);
            died = true;
            if (attacker != null) {
                LOGGER.info("Unit {} killed by {}", processGameUnitQueryDao.queryObjectId(unit),
                    processGameUnitQueryDao.queryObjectId(attacker));
            }
        }

        int afterHp = Math.max(0, processGameUnitQueryDao.queryCurrentHealth(unit));
        int actualDamage = Math.max(0, beforeHp - afterHp);

        if (actualDamage > 0) {
            gameUnitTableAccess.updateTotalDamageReceived(unit,
                processGameUnitQueryDao.queryTotalDamageReceived(unit) + actualDamage);
        }

        // 对齐 C++ ApplyHurt：attacker.CurAtkGUID / victim.CurEnemyGUID 仅在有效扣血时更新。
        if (attacker != null && actualDamage > 0) {
            gameUnitWriteAccess.setCurrentAttackerObjGuid(attacker, processGameUnitQueryDao.queryObjectId(unit));
            gameUnitWriteAccess.setCurrentEnemyObjGuid(unit, processGameUnitQueryDao.queryObjectId(attacker));
        }

        // 记录 HP 变化原因（用于广播 reason）：对齐 C++ ApplyHurt。
        if (actualDamage > 0) {
            if (normalAttack) {
                gameUnitTableAccess.updateLastHpChangeReason(unit, critical
                    ? GSToGC.HPMPChangeReason.BloastHurt
                    : GSToGC.HPMPChangeReason.NormalHurt);
            } else {
                gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.SkillHurt);
            }
        }

        // 对齐 C++：暴击时额外广播 NotifyBlastHurt（用于客户端表现）。
        if (critical && actualDamage > 0) {
            BattleNotifyGateway s = processGameUnitQueryDao.queryBattleSession(unit);
            if (s == null && attacker != null) {
                s = processGameUnitQueryDao.queryBattleSession(attacker);
            }
            if (s != null) {
                s.notifyBlastHurt(processGameUnitQueryDao.queryObjectId(unit), actualDamage);
            }
        }

        LOGGER.debug("Unit {} took final damage {}, current HP {} (absorbed={})",
            processGameUnitQueryDao.queryObjectId(unit),
            actualDamage, processGameUnitQueryDao.queryCurrentHealth(unit), absorbed);

        if (actualDamage > 0) {
            BattleUnitAccessRouting.behaviorAccess(unit, behaviorService)
                .recordDamageTakenForRobotAi(unit, actualDamage, attacker, now);
            gameUnitNotifyAccess.notifyDamageTaken(unit, actualDamage);
        }

        // 对齐 C++ 被动触发链（ApplyHurt 的末尾触发）。
        BattleEffectChainAccess session = attacker != null
            ? processGameUnitQueryDao.queryBattleSession(attacker)
            : processGameUnitQueryDao.queryBattleSession(unit);
        if (session == null) {
            session = processGameUnitQueryDao.queryBattleSession(unit);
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
        if (amount <= 0 || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        int oldHealth = processGameUnitQueryDao.queryCurrentHealth(unit);
        gameUnitTableAccess.updateCurrentHealth(unit, Math.min(processGameUnitQueryDao.queryMaxHealth(unit),
            processGameUnitQueryDao.queryCurrentHealth(unit) + amount));
        int actualHeal = processGameUnitQueryDao.queryCurrentHealth(unit) - oldHealth;
        if (actualHeal > 0) {
            gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
            gameUnitNotifyAccess.notifyHealthRestored(unit, actualHeal);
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
        if (processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        LOGGER.info("Unit {} died", processGameUnitQueryDao.queryObjectId(unit));
        long now = System.currentTimeMillis();
        BattleUnitAccessRouting.movementAccess(unit, movementService).stopMove(unit, false);
        gameUnitWriteAccess.setTarget(unit, null, gameUnitTableAccess);
        gameUnitTableAccess.updateAlive(unit, false);
        gameUnitTableAccess.updateDead(unit, true);
        gameUnitTableAccess.updateDeathTime(unit, now);
        gameUnitTableAccess.updateCurrentHealth(unit, 0);
        gameUnitTableAccess.updateDeathCount(unit, processGameUnitQueryDao.queryDeathCount(unit) + 1);
        gameUnitWriteAccess.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteAccess.setCurrentEnemyObjGuid(unit, 0);
        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService).clearSkillSyncState(unit);
        clearShield(unit);
        gameUnitWriteAccess.setUnderControl(unit, false);
        gameUnitWriteAccess.setStunned(unit, false, 0);
        gameUnitWriteAccess.setSilenced(unit, false, 0);
        gameUnitWriteAccess.setRooted(unit, false, 0);
        gameUnitWriteAccess.setBlinded(unit, false, 0);
        gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.NormalHurt);
        gameUnitNotifyAccess.notifyDead(unit, killer);
        if (unit instanceof Hero hero) {
            BattleUnitAccessRouting.behaviorAccess(hero, behaviorService).resetKillStreak(hero);
        }
    }

    /** 复活（按最大生命百分比），对齐迁移前 GameUnit.revive(int)。 */
    public void revive(GameUnit unit, int healthPercent) {
        if (!processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        LOGGER.info("Unit {} revived", processGameUnitQueryDao.queryObjectId(unit));
        BattleUnitAccessRouting.movementAccess(unit, movementService).stopMove(unit, false);
        gameUnitWriteAccess.setTarget(unit, null, gameUnitTableAccess);
        clearShield(unit);
        gameUnitTableAccess.updateAlive(unit, true);
        gameUnitTableAccess.updateDead(unit, false);
        gameUnitTableAccess.updateDeathTime(unit, 0);
        gameUnitWriteAccess.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteAccess.setCurrentEnemyObjGuid(unit, 0);
        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService).clearSkillSyncState(unit);
        gameUnitWriteAccess.setUnderControl(unit, false);
        gameUnitWriteAccess.setStunned(unit, false, 0);
        gameUnitWriteAccess.setSilenced(unit, false, 0);
        gameUnitWriteAccess.setRooted(unit, false, 0);
        gameUnitWriteAccess.setBlinded(unit, false, 0);
        gameUnitTableAccess.updateCurrentHealth(unit,
            Math.max(1, (int) (processGameUnitQueryDao.queryMaxHealth(unit) * healthPercent / 100.0)));
        gameUnitTableAccess.updateCurrentMana(unit, processGameUnitQueryDao.queryMaxMana(unit));
        resetPositionAfterRevive(unit);
        gameUnitTableAccess.updateReliving(unit, false);
        gameUnitTableAccess.updateReliveEndTimeMillis(unit, 0);
        gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitTableAccess.updateLastMpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitNotifyAccess.notifyRevived(unit);
    }

    /** 复活到指定 HP/MP，对齐迁移前 GameUnit.reviveTo(int, int)。 */
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        if (!processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        LOGGER.info("Unit {} revived (specified value)", processGameUnitQueryDao.queryObjectId(unit));
        BattleUnitAccessRouting.movementAccess(unit, movementService).stopMove(unit, false);
        gameUnitWriteAccess.setTarget(unit, null, gameUnitTableAccess);
        clearShield(unit);
        gameUnitTableAccess.updateAlive(unit, true);
        gameUnitTableAccess.updateDead(unit, false);
        gameUnitTableAccess.updateDeathTime(unit, 0);
        gameUnitWriteAccess.setCurrentAttackerObjGuid(unit, 0);
        gameUnitWriteAccess.setCurrentEnemyObjGuid(unit, 0);
        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService).clearSkillSyncState(unit);
        gameUnitWriteAccess.setUnderControl(unit, false);
        gameUnitWriteAccess.setStunned(unit, false, 0);
        gameUnitWriteAccess.setSilenced(unit, false, 0);
        gameUnitWriteAccess.setRooted(unit, false, 0);
        gameUnitWriteAccess.setBlinded(unit, false, 0);
        gameUnitTableAccess.updateCurrentHealth(unit,
            Math.max(1, Math.min(processGameUnitQueryDao.queryMaxHealth(unit), targetHp)));
        gameUnitTableAccess.updateCurrentMana(unit,
            Math.max(0, Math.min(processGameUnitQueryDao.queryMaxMana(unit), targetMp)));
        resetPositionAfterRevive(unit);
        gameUnitTableAccess.updateReliving(unit, false);
        gameUnitTableAccess.updateReliveEndTimeMillis(unit, 0);
        gameUnitTableAccess.updateLastHpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitTableAccess.updateLastMpChangeReason(unit, GSToGC.HPMPChangeReason.RecoverHurt);
        gameUnitNotifyAccess.notifyRevived(unit);
    }

    /** 复活后修正落点，对齐 C++ ResetPos（session 为空的 standalone 单位跳过）。 */
    private void resetPositionAfterRevive(GameUnit unit) {
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(unit);
        if (session == null) {
            return;
        }
        Position desired = gameObjectAccess.getPosition(unit);
        Position fixed = session.resetPos(desired, processGameUnitQueryDao.queryObjectId(unit), true, true, 8);
        if (fixed != null) {
            gameObjectAccess.setPosition(unit, fixed);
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
        } else if (processGameUnitQueryDao.queryCurrentHealth(unit) <= 0 && !processGameUnitQueryDao.queryDead(unit)) {
            die(unit);
        }
    }

    private void checkHeroDeadState(Hero hero) {
        if (!processHeroQueryDao.queryDead(hero)) {
            if (processHeroQueryDao.queryCurrentHealth(hero) <= 0) {
                die(hero);
            }
            return;
        }
        if (!processHeroQueryDao.queryReliving(hero)) {
            BattleLifecycleAccess session = capabilityProvider.getLifecycle(hero);
            if (session != null) {
                session.beginReliving(hero,
                    processHeroQueryDao.queryDeathTime(hero) + processHeroQueryDao.queryReliveTimeMillis(hero));
            }
            return;
        }
        if (System.currentTimeMillis() >= processHeroQueryDao.queryReliveEndTimeMillis(hero)) {
            BattleLifecycleAccess session = capabilityProvider.getLifecycle(hero);
            if (session != null) {
                session.rebornHero(processHeroQueryDao.queryObjectId(hero));
            }
        }
    }

    private void checkNpcDeadState(NPC npc) {
        if (processNpcQueryDao.queryCurrentHealth(npc) <= 0 && !processNpcQueryDao.queryDead(npc)) {
            die(npc);
            BattleUnitAccessRouting.behaviorAccess(npc, behaviorService).onDeath(npc);
        }
    }

    /** 清空护盾，对齐迁移前 GameUnit.clearShield()。 */
    public void clearShield(GameUnit unit) {
        gameUnitTableAccess.updateShieldValue(unit, 0);
        gameUnitTableAccess.updateShieldExpireTimeMillis(unit, 0);
    }

    /** 施加护盾，对齐迁移前 GameUnit.applyShield(int, long, long, boolean)。 */
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis,
        long durationMillis, boolean stackable) {
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        if (amount <= 0) {
            return;
        }
        long now = currentTimeMillis > 0 ? currentTimeMillis : System.currentTimeMillis();
        long expireAt = (durationMillis > 0) ? (now + durationMillis) : Long.MAX_VALUE;
        gameUnitWriteAccess.updateShieldState(unit, now);
        if (processGameUnitQueryDao.queryShieldValue(unit) <= 0) {
            gameUnitTableAccess.updateShieldValue(unit, amount);
            gameUnitTableAccess.updateShieldExpireTimeMillis(unit, expireAt);
            return;
        }
        if (stackable) {
            gameUnitTableAccess.updateShieldValue(unit, processGameUnitQueryDao.queryShieldValue(unit) + amount);
            gameUnitTableAccess.updateShieldExpireTimeMillis(unit,
                Math.max(processGameUnitQueryDao.queryShieldExpireTimeMillis(unit), expireAt));
        } else {
            gameUnitTableAccess.updateShieldValue(unit,
                Math.max(processGameUnitQueryDao.queryShieldValue(unit), amount));
            gameUnitTableAccess.updateShieldExpireTimeMillis(unit,
                Math.max(processGameUnitQueryDao.queryShieldExpireTimeMillis(unit), expireAt));
        }
    }

    /** 恢复生命（默认 reason），对齐迁移前 GameUnit.restoreHealth(int)。 */
    public void restoreHealth(GameUnit unit, int amount) {
        restoreHealth(unit, amount, GSToGC.HPMPChangeReason.RecoverHurt);
    }

    /** 恢复生命并指定 reason，对齐迁移前 GameUnit.restoreHealth(int, HPMPChangeReason)。 */
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        if (amount <= 0) {
            return;
        }
        int oldHealth = processGameUnitQueryDao.queryCurrentHealth(unit);
        gameUnitTableAccess.updateCurrentHealth(unit,
            Math.min(processGameUnitQueryDao.queryCurrentHealth(unit) + amount,
                processGameUnitQueryDao.queryMaxHealth(unit)));
        int actualRestore = processGameUnitQueryDao.queryCurrentHealth(unit) - oldHealth;
        if (actualRestore > 0) {
            gameUnitTableAccess.updateLastHpChangeReason(unit,
                reason != null ? reason : GSToGC.HPMPChangeReason.RecoverHurt);
            LOGGER.debug("Unit {} restored {} HP, current HP {}", processGameUnitQueryDao.queryObjectId(unit),
                actualRestore,
                processGameUnitQueryDao.queryCurrentHealth(unit));
            gameUnitNotifyAccess.notifyHealthRestored(unit, actualRestore);
        }
    }

    /** 扣除生命但不走受击被动链，对齐迁移前 GameUnit.consumeHealth(int, HPMPChangeReason)。 */
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return false;
        }
        if (amount <= 0) {
            return true;
        }
        if (processGameUnitQueryDao.queryCurrentHealth(unit) < amount) {
            return false;
        }
        long now = System.currentTimeMillis();
        gameUnitTableAccess.updateLastDamageTakenTimeMillis(unit, now);
        gameUnitTableAccess.updateHealthRecoverAccumulator(unit, 0);
        gameUnitTableAccess.updateLastHealthRecoverTime(unit, now);
        gameUnitTableAccess.updateCurrentHealth(unit, processGameUnitQueryDao.queryCurrentHealth(unit) - amount);
        gameUnitTableAccess.updateLastHpChangeReason(unit,
            reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume);
        gameUnitNotifyAccess.notifyDamageTaken(unit, amount);
        if (processGameUnitQueryDao.queryCurrentHealth(unit) <= 0) {
            die(unit);
        }
        return true;
    }

    /** 恢复 / 消耗魔力，对齐迁移前 GameUnit.restoreMana(int)。 */
    public void restoreMana(GameUnit unit, int amount) {
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        if (amount == 0) {
            return;
        }
        int oldMana = processGameUnitQueryDao.queryCurrentMana(unit);
        if (amount < 0) {
            long now = System.currentTimeMillis();
            gameUnitTableAccess.updateLastManaConsumeTimeMillis(unit, now);
            gameUnitTableAccess.updateManaRecoverAccumulator(unit, 0);
            gameUnitTableAccess.updateLastManaRecoverTime(unit, now);
        }
        int next = processGameUnitQueryDao.queryCurrentMana(unit) + amount;
        if (next < 0) {
            next = 0;
        } else if (next > processGameUnitQueryDao.queryMaxMana(unit)) {
            next = processGameUnitQueryDao.queryMaxMana(unit);
        }
        gameUnitTableAccess.updateCurrentMana(unit, next);
        int delta = processGameUnitQueryDao.queryCurrentMana(unit) - oldMana;
        if (delta != 0) {
            gameUnitTableAccess.updateLastMpChangeReason(unit, amount < 0
                ? GSToGC.HPMPChangeReason.SkillConsume
                : GSToGC.HPMPChangeReason.RecoverHurt);
            LOGGER.debug("Unit {} mana changed by {}, current mana {}", processGameUnitQueryDao.queryObjectId(unit),
                delta,
                processGameUnitQueryDao.queryCurrentMana(unit));
            gameUnitNotifyAccess.notifyManaRestored(unit, delta);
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
            gameUnitTableAccess.updateAttack(unit, processGameUnitQueryDao.queryAttack(unit) + delta);
        } else if (type == AttributeType.DEFENSE) {
            gameUnitTableAccess.updateDefense(unit, processGameUnitQueryDao.queryDefense(unit) + delta);
        } else if (type == AttributeType.SPEED) {
            gameUnitWriteAccess.setSpeed(unit, gameUnitQueryAccess.getSpeed(unit) + delta);
        } else if (type == AttributeType.MAX_HEALTH) {
            gameUnitTableAccess.updateMaxHealth(unit,
                Math.max(1, (int) (processGameUnitQueryDao.queryMaxHealth(unit) + delta)));
            if (processGameUnitQueryDao.queryCurrentHealth(unit) > processGameUnitQueryDao.queryMaxHealth(unit)) {
                gameUnitTableAccess.updateCurrentHealth(unit, processGameUnitQueryDao.queryMaxHealth(unit));
            }
        } else if (type == AttributeType.CURRENT_HEALTH) {
            gameUnitTableAccess.updateCurrentHealth(unit, Math.max(0,
                Math.min(processGameUnitQueryDao.queryMaxHealth(unit),
                    (int) (processGameUnitQueryDao.queryCurrentHealth(unit) + delta))));
        } else if (type == AttributeType.HEALTH_RECOVER_RATE) {
            gameUnitTableAccess.updateHealthRecoverRate(unit,
                Math.max(0, processGameUnitQueryDao.queryHealthRecoverRate(unit) + delta));
        } else if (type == AttributeType.HEALTH_RECOVER_DELAY) {
            gameUnitWriteAccess.setHealthRecoverDelay(unit,
                Math.max(0, processGameUnitQueryDao.queryHealthRecoverDelay(unit) + (long) delta));
        } else if (type == AttributeType.MAX_MANA) {
            gameUnitTableAccess.updateMaxMana(unit,
                Math.max(0, (int) (processGameUnitQueryDao.queryMaxMana(unit) + delta)));
            if (processGameUnitQueryDao.queryCurrentMana(unit) > processGameUnitQueryDao.queryMaxMana(unit)) {
                gameUnitTableAccess.updateCurrentMana(unit, processGameUnitQueryDao.queryMaxMana(unit));
            }
        } else if (type == AttributeType.CURRENT_MANA) {
            gameUnitTableAccess.updateCurrentMana(unit, Math.max(0,
                Math.min(processGameUnitQueryDao.queryMaxMana(unit),
                    (int) (processGameUnitQueryDao.queryCurrentMana(unit) + delta))));
        } else if (type == AttributeType.MANA_RECOVER_RATE) {
            gameUnitTableAccess.updateManaRecoverRate(unit,
                Math.max(0, processGameUnitQueryDao.queryManaRecoverRate(unit) + delta));
        } else if (type == AttributeType.MANA_RECOVER_DELAY) {
            gameUnitWriteAccess.setManaRecoverDelay(unit,
                Math.max(0, processGameUnitQueryDao.queryManaRecoverDelay(unit) + (long) delta));
        } else if (type == AttributeType.CRITICAL_RATE) {
            gameUnitWriteAccess.setCriticalRate(unit,
                Math.max(0, Math.min(1, processGameUnitQueryDao.queryCriticalRate(unit) + delta)));
        } else if (type == AttributeType.CRITICAL_DAMAGE) {
            gameUnitWriteAccess.setCritDamage(unit,
                Math.max(0, Math.min(100000, processGameUnitQueryDao.queryCritDamage(unit) + (int) delta)));
        } else if (type == AttributeType.DODGE_RATE) {
            gameUnitTableAccess.updateDodgeRate(unit,
                Math.max(0, Math.min(10000, processGameUnitQueryDao.queryDodgeRate(unit) + (int) delta)));
        } else if (type == AttributeType.DAMAGE_REDUCE_RATE) {
            gameUnitWriteAccess.setDamageReduceRate(unit, Math.max(0,
                Math.min(10000, processGameUnitQueryDao.queryDamageReduceRate(unit) + (int) delta)));
        } else if (type == AttributeType.ARMOR_PENETRATION) {
            gameUnitWriteAccess.setArmorPenetration(unit,
                Math.max(0, processGameUnitQueryDao.queryArmorPenetration(unit) + (int) delta));
        } else if (type == AttributeType.GOLD) {
            LOGGER.warn("Attempted to modify gold attribute in GameUnit, but it is not managed by this class");
        }
    }

    /** 属性增减：以下 12 个方法对齐迁移前 GameUnit 的同名方法。 */
    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        gameUnitTableAccess.updatePhysicalAttack(unit, processGameUnitQueryDao.queryPhysicalAttack(unit) + value);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        gameUnitTableAccess.updatePhysicalAttack(unit,
            Math.round(processGameUnitQueryDao.queryPhysicalAttack(unit) * multiplier));
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        gameUnitTableAccess.updateMagicAttack(unit, processGameUnitQueryDao.queryMagicAttack(unit) + value);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        gameUnitTableAccess.updateMagicAttack(unit,
            Math.round(processGameUnitQueryDao.queryMagicAttack(unit) * multiplier));
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        gameUnitTableAccess.updatePhysicalDefense(unit, processGameUnitQueryDao.queryPhysicalDefense(unit) + value);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        gameUnitTableAccess.updatePhysicalDefense(unit,
            Math.round(processGameUnitQueryDao.queryPhysicalDefense(unit) * multiplier));
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        gameUnitTableAccess.updateMagicDefense(unit, processGameUnitQueryDao.queryMagicDefense(unit) + value);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        gameUnitTableAccess.updateMagicDefense(unit,
            Math.round(processGameUnitQueryDao.queryMagicDefense(unit) * multiplier));
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        gameUnitWriteAccess.setMoveSpeed(unit, gameUnitQueryAccess.getMoveSpeed(unit) + value);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        gameUnitWriteAccess.setMoveSpeed(unit, gameUnitQueryAccess.getMoveSpeed(unit) * multiplier);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        int oldAttackSpeed = processGameUnitQueryDao.queryAttackSpeed(unit);
        int newAttackSpeed = oldAttackSpeed + value;
        gameUnitTableAccess.updateAttackSpeed(unit, newAttackSpeed);
        notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        int oldAttackSpeed = processGameUnitQueryDao.queryAttackSpeed(unit);
        int newAttackSpeed = Math.round(oldAttackSpeed * multiplier);
        gameUnitTableAccess.updateAttackSpeed(unit, newAttackSpeed);
        notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    /** CP 变更：对齐迁移前 GameUnit.changePersonalCp / changeTeamCp。 */
    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        int next = processGameUnitQueryDao.queryPersonalCp(unit) + delta;
        if (next < 0) {
            return false;
        }
        gameUnitWriteAccess.setPersonalCp(unit, next);
        return true;
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        int next = processGameUnitQueryDao.queryTeamCp(unit) + delta;
        if (next < 0) {
            return false;
        }
        gameUnitWriteAccess.setTeamCp(unit, next);
        return true;
    }

    /** 加入击杀统计，对齐迁移前 GameUnit.addKill(GameUnit)。 */
    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        gameUnitTableAccess.updateKillCount(unit, processGameUnitQueryDao.queryKillCount(unit) + 1);
        LOGGER.debug("Unit {} killed {}, total kills: {}", processGameUnitQueryDao.queryObjectId(unit),
            processGameUnitQueryDao.queryObjectId(victim),
            processGameUnitQueryDao.queryKillCount(unit));
        gameUnitNotifyAccess.notifyKillAchieved(unit, victim);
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
        BattleUnitLookup lookup = processGameUnitQueryDao.queryBattleSession(unit);
        BattleIdentityAccess identity = processGameUnitQueryDao.queryBattleSession(unit);
        if (lookup == null || identity == null) {
            return;
        }
        UnitSkillManagerAccess skillManager =
            lookup.getSkillManager(processGameUnitQueryDao.queryObjectId(unit));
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
        if (processGameUnitQueryDao.queryCurrentHealth(unit) >= processGameUnitQueryDao.queryMaxHealth(unit)
            || processGameUnitQueryDao.queryHealthRecoverRate(unit) <= 0 || deltaTime <= 0) {
            return;
        }
        boolean inSpring = isHeroInSpring(unit);
        // 对齐 C++ SSGameUnit.cpp:107-174：CheckRecover 无受伤延迟门禁，泉水中立即恢复
        if (!inSpring && processGameUnitQueryDao.queryHealthRecoverDelay(unit) > 0
            && processGameUnitQueryDao.queryLastDamageTakenTimeMillis(unit) > 0
            && currentTime - processGameUnitQueryDao.queryLastDamageTakenTimeMillis(unit) < processGameUnitQueryDao
                .queryHealthRecoverDelay(unit)) {
            return;
        }
        double recoverRate = processGameUnitQueryDao.queryHealthRecoverRate(unit);
        if (inSpring) {
            // 对齐 C++ SSGameUnit.cpp:136：MaxHP * 20 / 100.0f，每秒额外补 20% 最大生命
            recoverRate += processGameUnitQueryDao.queryMaxHealth(unit) * BattleSystemConsts.SPRING_RECOVER_RATIO;
        }
        double accumulator = processGameUnitQueryDao.queryHealthRecoverAccumulator(unit)
            + recoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) accumulator;
        if (recoverAmount > 0) {
            restoreHealth(unit, recoverAmount);
            accumulator -= recoverAmount;
            gameUnitTableAccess.updateLastHealthRecoverTime(unit, currentTime);
        }
        gameUnitTableAccess.updateHealthRecoverAccumulator(unit, accumulator);
    }

    /** 魔力自动恢复，对齐迁移前 GameUnit.recoverMana，叠加 C++ CheckRecover 泉水加成。 */
    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        if (processGameUnitQueryDao.queryCurrentMana(unit) >= processGameUnitQueryDao.queryMaxMana(unit)
            || processGameUnitQueryDao.queryManaRecoverRate(unit) <= 0 || deltaTime <= 0) {
            return;
        }
        boolean inSpring = isHeroInSpring(unit);
        // 对齐 C++ SSGameUnit.cpp:107-174：CheckRecover 无法力消耗延迟门禁，泉水中立即恢复
        if (!inSpring && processGameUnitQueryDao.queryManaRecoverDelay(unit) > 0
            && processGameUnitQueryDao.queryLastManaConsumeTimeMillis(unit) > 0
            && currentTime - processGameUnitQueryDao.queryLastManaConsumeTimeMillis(unit) < processGameUnitQueryDao
                .queryManaRecoverDelay(unit)) {
            return;
        }
        double recoverRate = processGameUnitQueryDao.queryManaRecoverRate(unit);
        if (inSpring) {
            // 对齐 C++ SSGameUnit.cpp:162：MaxMP * 20 / 100.0f，每秒额外补 20% 最大法力
            recoverRate += processGameUnitQueryDao.queryMaxMana(unit) * BattleSystemConsts.SPRING_RECOVER_RATIO;
        }
        double accumulator = processGameUnitQueryDao.queryManaRecoverAccumulator(unit)
            + recoverRate * (deltaTime / 1000.0);
        int recoverAmount = (int) accumulator;
        if (recoverAmount > 0) {
            restoreMana(unit, recoverAmount);
            accumulator -= recoverAmount;
            gameUnitTableAccess.updateLastManaRecoverTime(unit, currentTime);
        }
        gameUnitTableAccess.updateManaRecoverAccumulator(unit, accumulator);
    }

    /** 战斗心跳，对齐迁移前 GameUnit.heartBeat。 */
    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        if (gameUnitQueryAccess.getBuffManager(unit) != null) {
            gameUnitQueryAccess.getBuffManager(unit).heartBeat(currentTime, tickSpan);
        }
        gameUnitWriteAccess.updateShieldState(unit, currentTime);
        updateControlStates(unit, currentTime);
    }

    /** 控制状态刷新，对齐迁移前 GameUnit.updateControlStates。 */
    private void updateControlStates(GameUnit unit, long currentTime) {
        if (processGameUnitQueryDao.queryStunned(unit)
            && currentTime >= processGameUnitQueryDao.queryStunEndTime(unit)) {
            gameUnitWriteAccess.setStunned(unit, false, 0L);
        }
        if (processGameUnitQueryDao.querySilenced(unit)
            && currentTime >= processGameUnitQueryDao.querySilenceEndTime(unit)) {
            gameUnitWriteAccess.setSilenced(unit, false, 0L);
        }
        if (processGameUnitQueryDao.queryRooted(unit)
            && currentTime >= processGameUnitQueryDao.queryRootEndTime(unit)) {
            gameUnitWriteAccess.setRooted(unit, false, 0L);
        }
        if (processGameUnitQueryDao.queryBlinded(unit)
            && currentTime >= processGameUnitQueryDao.queryBlindEndTime(unit)) {
            gameUnitWriteAccess.setBlinded(unit, false, 0L);
        }
        if (processGameUnitQueryDao.queryDisarmed(unit)
            && currentTime >= processGameUnitQueryDao.queryDisarmEndTime(unit)) {
            gameUnitWriteAccess.setDisarmed(unit, false, 0L);
        }
        if (gameUnitQueryAccess.isMoving(unit) && gameUnitQueryAccess.getMoveMode(unit) != MoveMode.FORCE) {
            if (gameUnitQueryAccess.isUnderControl(unit) || processGameUnitQueryDao.queryStunned(unit)
                || processGameUnitQueryDao.queryRooted(unit)) {
                BattleUnitAccessRouting.movementAccess(unit, movementService).stopMove(unit, false);
            }
        }
    }

    /** 初始化单位生命周期状态，按类型分发（迁移前 GameObject.initialize 链，见 D16）。 */
    @Override
    public void initialize(GameUnit unit) {
        LOGGER.info("Initialized GameUnit: {}", processGameUnitQueryDao.queryObjectId(unit));
        gameUnitTableAccess.updateAlive(unit, true);
        gameUnitTableAccess.updateDead(unit, false);
        gameUnitTableAccess.updateCurrentHealth(unit, processGameUnitQueryDao.queryMaxHealth(unit));
        gameUnitTableAccess.updateCurrentMana(unit, processGameUnitQueryDao.queryMaxMana(unit));
        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService).activate(unit);
        if (unit instanceof Hero hero) {
            LOGGER.info("Initialized Hero: userId={}, heroId={}, heroName={}, nickname={}",
                processHeroQueryDao.queryUserId(hero), processHeroQueryDao.queryHeroTypeId(hero),
                processHeroQueryDao.queryHeroName(hero), processHeroQueryDao.queryNickname(hero));
        } else if (unit instanceof NPC npc) {
            LOGGER.info("Initialized NPC: npcId={}, npcName={}, camp={}",
                processNpcQueryDao.queryNpcTypeId(npc), processNpcQueryDao.queryNpcName(npc),
                processNpcQueryDao.queryCamp(npc));
        }
    }

    /** 销毁单位生命周期状态，按类型分发（迁移前 GameObject.destroy 链，见 D16）。 */
    @Override
    public void destroy(GameUnit unit) {
        if (unit instanceof Hero hero) {
            LOGGER.info("Destroyed Hero: userId={}, heroId={}", processHeroQueryDao.queryUserId(hero),
                processHeroQueryDao.queryHeroTypeId(hero));
        } else if (unit instanceof NPC npc) {
            LOGGER.info("Destroyed NPC: npcId={}, npcName={}", processNpcQueryDao.queryNpcTypeId(npc),
                processNpcQueryDao.queryNpcName(npc));
        }
        LOGGER.info("Destroyed GameUnit: {}", processGameUnitQueryDao.queryObjectId(unit));
        gameUnitTableAccess.updateAlive(unit, false);
        gameUnitTableAccess.updateDead(unit, true);
        processGameUnitQueryDao.queryListeners(unit).clear();
        BattleUnitAccessRouting.behaviorAccess(unit, behaviorService).deactivate(unit);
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
            AiBehaviorAccess ai = gameUnitQueryAccess.getAiController(npc);
            if (ai != null) {
                try {
                    int tickSpan = (deltaTime > Integer.MAX_VALUE) ? Integer.MAX_VALUE
                        : (int) Math.max(0, deltaTime);
                    ai.heartBeat(currentTime, tickSpan);
                } catch (Exception e) {
                    LOGGER.debug("NPC AiBehaviorService heartbeat failed: unit={}",
                        processNpcQueryDao.queryObjectId(npc),
                        e);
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
        double dx = processGameUnitQueryDao.queryPosX(unit) - processHeroQueryDao.queryBornX(hero);
        double dz = processGameUnitQueryDao.queryPosZ(unit) - processHeroQueryDao.queryBornZ(hero);
        double radius = BattleSystemConsts.SPRING_RECOVER_RADIUS;
        // 对齐 C++ Vector3D.h:49-55：XZ 平面平方距离严格小于半径平方，忽略 Y 轴
        return dx * dx + dz * dz < radius * radius;
    }

    /** 通用心跳：恢复 / 移动 / 死亡检查，对齐迁移前 GameUnit.onHeartBeat。 */
    private void heartbeatCommon(GameUnit unit, long currentTime, long deltaTime) {
        if (!processGameUnitQueryDao.queryAlive(unit)) {
            checkDeadState(unit);
            return;
        }
        recoverHealth(unit, currentTime, deltaTime);
        recoverMana(unit, currentTime, deltaTime);
        if (battlePojoAccess.getMovement(unit).moving) {
            BattleUnitAccessRouting.movementAccess(unit, movementService).updateMove(unit, currentTime, deltaTime);
        }
        checkDeadState(unit);
    }
}
