package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;

/**
 * 战斗图的初始化阶段：集中承接能力域句柄与承载者之间的双向延迟解析。
 *
 * <p>单轨化批 3 收口：这些 {@code bindXxx} 不能写进 {@code @Inject} 构造器
 * （句柄与 bundle 互相需要对方的构造依赖会形成 {@code [Dagger/DependencyCycle]}），
 * 故由图构造本初始化器，在图装配完成后一次性执行。参数从 {@link BattleAssembler}
 * 的公开字段取用，保证与根对象 / 图内节点持有同一实例。
 *
 * <p>{@code BattleGraphInitializer} SHALL NOT 注入 {@link BattleSession}：
 * {@code provideBattleSession} 会调用本初始化器，注入根对象即形成编译期环。
 */
@BattleScope
public class BattleGraphInitializer implements InBattleService {

    private final BattleCapabilityBundle bundle;

    private final BattleTickDispatcher tickDispatcher;

    /** 由图构造初始化器，注入本场唯一的能力发布承载者与 tick 分发器。 */
    @Inject
    public BattleGraphInitializer(BattleCapabilityBundle bundle, BattleTickDispatcher tickDispatcher) {
        this.bundle = bundle;
        this.tickDispatcher = tickDispatcher;
    }

    /**
     * 执行全部后置 bind，完成构造期无法表达的双向依赖。
     *
     * @param assembler 本场装配结果（提供运行期构造的承载者）
     * @param session 本场战斗根对象（仅用于心跳委托）
     */
    public void initialize(BattleAssembler assembler, BattleSession session) {
        assembler.messageHandle.bindMessageGateway(assembler.messageGateway);
        assembler.notifyHandle.bindNotifyGateway(assembler.notifyGateway);
        tickDispatcher.bindActorTickDelegate(new ActorTickDelegate(assembler.lifecycleCoordinator));
        tickDispatcher.bindHeartbeatDelegate(new SessionHeartbeatDelegate(session));
        assembler.guideAccess.bindPartialGateway(assembler.partialGateway);
        assembler.commandAccess.bindDependencies(bundle, assembler.heroAiQueryService,
            assembler.notifyService, assembler.playerRuntimeService, assembler.worldLifecycleService,
            assembler.spawnSystem, assembler.sightSystem, assembler.reconnectSnapshotService,
            assembler.unitRegistry, assembler.sightRegistrationService, assembler.robotSkillMemory,
            assembler.playerMembershipService, assembler.effectManager);
        assembler.effectChainAccess.bindDependencies(assembler.effectChainFacade, bundle,
            assembler.passiveSkillManager, assembler.sightSystem, assembler.unitFactory,
            assembler.aiFactory, assembler.effectFactory);
        assembler.unitSpaceLookup.bindDependencies(assembler.partialGateway, assembler.lookupGateway,
            assembler.commandAccess, assembler.mapNpcManager);
        assembler.playerIntentLookup.bindDependencies(assembler.commandAccess,
            assembler.lookupGateway, assembler.playerRuntimeService, assembler.heroAiQueryService);
        assembler.lifecycleAccess.bindDependencies(assembler.battleRecoveryAppService,
            assembler.commandAccess, assembler.partialGateway, assembler.heroAssistService,
            assembler.reconnectSnapshotService, assembler.runtimeContext.getBattleId());
        assembler.lifecycleCoordinator.bindDependencies(tickDispatcher,
            assembler.specializedLifecycle, assembler.runtimeState, assembler.lookupGateway,
            assembler.threadContext);
    }
}
