package com.gzc.just.play.last.war.sceneserver.battle.world;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 单位对象图能力域集合：按窄接口聚合本场战斗的具名承载者，供单位构造链注入。
 *
 * <p>替代原 {@code BattleUnitContext} 单字段聚合句柄；消费端经 GameUnitUtils 的 typed getter
 * 按能力域取用，调用点签名不变。
 */
@Getter
public class BattleCapabilityBundle implements InBattlePojo {

    private final BattleCombatAccess combatAccess;
    private final BattleMovementAccess movementAccess;
    private final BattleUnitBehaviorAccess behaviorAccess;
    private final BattleUnitLookup unitLookup;
    private final BattleUnitSpaceLookup unitSpace;
    private final BattleMessageGateway messageGateway;
    private final BattlePlayerIntentLookup playerIntent;
    private final BattleIdentityAccess identity;
    private final BattleConfigLookup configLookup;
    private final BattleRobotSkillMemoryAccess robotSkillMemory;
    private final BattleEffectChainAccess effectChain;
    private final BattleLifecycleAccess lifecycle;
    private final BattleNotifyGateway notifyGateway;
    private final BattleOutboundGateway outbound;
    private final BattleGuideAccess guideAccess;

    public BattleCapabilityBundle(
        BattleCombatAccess combatAccess,
        BattleMovementAccess movementAccess,
        BattleUnitBehaviorAccess behaviorAccess,
        BattleUnitLookup unitLookup,
        BattleUnitSpaceLookup unitSpace,
        BattleMessageGateway messageGateway,
        BattlePlayerIntentLookup playerIntent,
        BattleIdentityAccess identity,
        BattleConfigLookup configLookup,
        BattleRobotSkillMemoryAccess robotSkillMemory,
        BattleEffectChainAccess effectChain,
        BattleLifecycleAccess lifecycle,
        BattleNotifyGateway notifyGateway,
        BattleOutboundGateway outbound,
        BattleGuideAccess guideAccess) {
        this.combatAccess = combatAccess;
        this.movementAccess = movementAccess;
        this.behaviorAccess = behaviorAccess;
        this.unitLookup = unitLookup;
        this.unitSpace = unitSpace;
        this.messageGateway = messageGateway;
        this.playerIntent = playerIntent;
        this.identity = identity;
        this.configLookup = configLookup;
        this.robotSkillMemory = robotSkillMemory;
        this.effectChain = effectChain;
        this.lifecycle = lifecycle;
        this.notifyGateway = notifyGateway;
        this.outbound = outbound;
        this.guideAccess = guideAccess;
    }
}
