package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 进程级能力域路由：无状态，按单位所属战斗选择本场实例或同族回退服务。
 *
 * <p>承接 {@code GameUnitQueryService.getXxxAccess(unit)} 的
 * {@code session != null ? session : new XxxService(...)} 语义，回退实例由编译期图
 * 注入或装配期后置 bind 提供，SHALL NOT 在运行期手工 new 三层契约类。
 */
public class BattleUnitAccessRouting {

    /** 取得战斗能力域，无 session 时回落到本场战斗能力域 service。 */
    public static BattleCombatAccess combatAccess(GameUnit unit, BattleUnitCombatService fallback) {
        BattleCombatAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : fallback;
    }

    /** 取得行为能力域，无 session 时回落到本场行为能力域 service。 */
    public static BattleUnitBehaviorAccess behaviorAccess(GameUnit unit,
        BattleUnitBehaviorService fallback) {
        BattleUnitBehaviorAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : fallback;
    }

    /** 取得移动能力域，无 session 时回落到本场移动能力域 service。 */
    public static BattleMovementAccess movementAccess(GameUnit unit,
        BattleUnitMovementService fallback) {
        BattleMovementAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : fallback;
    }
}
