package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 战斗单位能力视图：运行时动态对象经 GameUnit.getSession() 持有的一组能力契约。
 *
 * <p>对齐 design D5 / C++ CSSGameUnit 构造器带 CSSBattle*：单位持有战斗级引用是 C++ 原生形态，
 * 要收窄的是类型——从具体战斗根类收成单位实际需要的那组能力。
 * 本接口退化为纯继承组合：13 个能力域窄接口的方法经由 extends 提供，自身不再声明方法；
 * 由 BattleSession 统一实现。运行时对象 SHALL 依赖所需的窄接口，SHALL NOT 直接依赖本聚合契约。
 */
public interface BattleContextView extends BattleConfigLookup, BattleNotifyGateway,
    BattleUnitSpaceLookup, BattlePlayerIntentLookup, BattleEffectChainAccess,
    BattleIdentityAccess, BattleMessageGateway, BattleGuideAccess, BattleLifecycleAccess,
    BattleCombatAccess, BattleMovementAccess, BattleUnitBehaviorAccess,
    BattleRobotSkillMemoryAccess {
}
