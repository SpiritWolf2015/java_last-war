package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗单位伤害与治疗能力：由本场 BattleSession 委托给 combat service 承接。
 *
 * <p>贫血化 3a 的渐进委托缝——GameUnit 上的同名方法只做参数转发，全部计算与状态变更逻辑
 * 位于 BattleUnitCombatService。委托方法在 3b（死亡复活链）完成后统一删除，调用点改为
 * 直接依赖本接口；本接口由 BattleUnitContext 继承，调用方经 unit.getSession() 取得本场实例。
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
}
