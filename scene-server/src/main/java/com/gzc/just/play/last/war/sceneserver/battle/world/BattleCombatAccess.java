package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗单位伤害、资源、属性、心跳与生命周期能力：由本场 BattleSession 委托给 combat service 承接。
 *
 * <p>贫血化 3a~7a 逐步把 GameUnit 的伤害 / 治疗 / 死亡 / 资源 / 属性 / CP / 击杀 / tick 逻辑迁入
 * BattleUnitCombatService；3b 的 5.2d 已闭合渐进委托缝，调用点统一经 unit.getCombatAccess() 取得
 * 本场实例（standalone 单位回退到无状态 service）。7b-1 再把 GameObject 继承体系的
 * initialize / destroy / onHeartBeat 生命周期链按类型分发迁入同一 service。
 * 本接口由 BattleCapabilityBundle 继承，不提供跨战斗的全局反查入口。
 */
public interface BattleCombatAccess {

    void takeDamage(GameUnit unit, int damage);

    void takeDamage(GameUnit unit, int damage, GameUnit attacker);

    void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker);

    void takeFinalDamage(GameUnit unit, int damage);

    int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue, long currentTimeMillis);

    int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, int rawHurtValue);

    int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue);

    void heal(GameUnit unit, int amount);

    void die(GameUnit unit);

    void die(GameUnit unit, GameUnit killer);

    void revive(GameUnit unit, int healthPercent);

    void reviveTo(GameUnit unit, int targetHp, int targetMp);

    void checkDeadState(GameUnit unit);

    void clearShield(GameUnit unit);

    void applyShield(GameUnit unit, int amount, long currentTimeMillis,
        long durationMillis, boolean stackable);

    void restoreHealth(GameUnit unit, int amount);

    void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason);

    boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason);

    void restoreMana(GameUnit unit, int amount);

    void modifyAttribute(GameUnit unit, AttributeType type, double delta);

    void addPhysicalAttack(GameUnit unit, int value);

    void multiplyPhysicalAttack(GameUnit unit, float multiplier);

    void addMagicAttack(GameUnit unit, int value);

    void multiplyMagicAttack(GameUnit unit, float multiplier);

    void addPhysicalDefense(GameUnit unit, int value);

    void multiplyPhysicalDefense(GameUnit unit, float multiplier);

    void addMagicDefense(GameUnit unit, int value);

    void multiplyMagicDefense(GameUnit unit, float multiplier);

    void addMoveSpeed(GameUnit unit, int value);

    void multiplyMoveSpeed(GameUnit unit, float multiplier);

    void addAttackSpeed(GameUnit unit, int value);

    void multiplyAttackSpeed(GameUnit unit, float multiplier);

    boolean changePersonalCp(GameUnit unit, int delta);

    boolean changeTeamCp(GameUnit unit, int delta);

    void addKill(GameUnit unit, GameUnit victim);

    void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died);

    void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed);

    void recoverHealth(GameUnit unit, long currentTime, long deltaTime);

    void recoverMana(GameUnit unit, long currentTime, long deltaTime);

    void heartBeat(GameUnit unit, long currentTime, int tickSpan);

    /** 初始化单位生命周期状态，按 Hero / NPC / 通用 GameUnit 分发（迁移前 GameObject.initialize 链）。 */
    void initialize(GameUnit unit);

    /** 销毁单位生命周期状态，按类型分发（迁移前 GameObject.destroy 链）。 */
    void destroy(GameUnit unit);

    /** 单位心跳钩子，按类型分发恢复 / 移动 / 死亡检查 / AI（迁移前 GameObject.onHeartBeat 链）。 */
    void onHeartBeat(GameUnit unit, long currentTime, long deltaTime);
}
