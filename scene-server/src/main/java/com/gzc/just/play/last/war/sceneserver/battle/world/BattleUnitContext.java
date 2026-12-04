package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 单位运行时能力上下文：单位构造链与运行时动态对象实际需要的那组能力契约。
 *
 * <p>对齐 design D34 方案 Z：把根对象原先的 13 个直接父接口重组为
 * 本接口（14 个能力域窄接口，含 3 个间接父契约）与 {@link BattleGuideAccess}，
 * 方法集合逐字不变。单位侧只依赖本接口，SHALL NOT 再声明聚合契约
 * 能力由 {@code BattleUnitCapabilitySource} 对外发布，根对象不再实现聚合契约。
 *
 * <p>本接口自身不声明任何方法，仅做能力域组合，避免成为第二套方法定义来源。
 */
public interface BattleUnitContext extends BattleCombatAccess, BattleConfigLookup,
    BattleEffectChainAccess, BattleIdentityAccess, BattleLifecycleAccess, BattleMessageGateway,
    BattleMovementAccess, BattleNotifyGateway, BattleOutboundGateway, BattlePlayerIntentLookup,
    BattleRobotSkillMemoryAccess, BattleUnitBehaviorAccess, BattleUnitLookup,
    BattleUnitSpaceLookup {
}
