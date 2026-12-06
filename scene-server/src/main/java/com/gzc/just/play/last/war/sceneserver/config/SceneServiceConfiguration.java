package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerHandler;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 场景服业务服务的显式 bean 清单（8.2d-2-3f 第二子批）。
 *
 * <p>8 个类由工厂方法按依赖参数构造注入，字段上 SHALL NOT 残留 {@code @Inject}；
 * 无参构造仅兼容历史测试反射注入，SHALL NOT 作为第二套装配入口。`GateServerHandler` 是
 * {@code @MessageHandler}，由清单注册后仍被 {@code List<SimpleMessageHandler>} 收集，注册链不断。
 */
public class SceneServiceConfiguration {

    /** 构造战斗计算应用服务。 */
    public BattleCombatAppService battleCombatAppService(
        BattleService battleService, BattleCommandExecutor battleCommandExecutor,
        TargetSelectionService targetSelectionService) {
        return new BattleCombatAppService(battleService, battleCommandExecutor, targetSelectionService);
    }

    /** 构造入场应用服务。 */
    public BattleEntryAppService battleEntryAppService(
        BattleService battleService, BattlePhaseDurationConfig battlePhaseDurationConfig,
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleReconnectAssembler battleReconnectAssembler) {
        return new BattleEntryAppService(
            battleService,
            battlePhaseDurationConfig,
            enhancedBattleSessionManager,
            battleReconnectAssembler);
    }

    /** 构造阶段应用服务。 */
    public BattlePhaseAppService battlePhaseAppService(
        BattleService battleService,
        BattleCommandExecutor battleCommandExecutor) {
        return new BattlePhaseAppService(battleService, battleCommandExecutor);
    }

    /** 构造战斗服务（被图入口 / seed 注入，SHALL 保持 bean 形态）。 */
    public BattleService battleService(
        BattlePhaseDurationConfig battlePhaseDurationConfig,
        HeroBirthConfigManager heroBirthConfigManager,
        EnhancedBattleSessionManager enhancedBattleSessionManager, GateServerManager gateServerManager,
        BattleHeroTypeAssigner battleHeroTypeAssigner, UnitConfigManager unitConfigManager) {
        return new BattleService(
            battlePhaseDurationConfig,
            heroBirthConfigManager,
            enhancedBattleSessionManager,
            gateServerManager,
            battleHeroTypeAssigner,
            unitConfigManager);
    }

    /** 构造全量战报同步服务。 */
    public BattleSyncAllBattleInfoService battleSyncAllBattleInfoService() {
        return new BattleSyncAllBattleInfoService();
    }

    /** 构造战斗命令执行器。 */
    public BattleCommandExecutor battleCommandExecutor(
        BattleService battleService,
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new BattleCommandExecutor(battleService, enhancedBattleSessionManager);
    }

    /** 构造 GS 消息处理器（{@code @MessageHandler}，SHALL 保持显式清单注册）。 */
    public GateServerHandler gateServerHandler(GateServerManager gateServerManager) {
        return new GateServerHandler(gateServerManager);
    }

    /** 构造战斗消息路由服务。 */
    public BattleMessageRoutingService battleMessageRoutingService(
        BattleMessageParser battleMessageParser,
        BattleMessageService battleMessageService) {
        return new BattleMessageRoutingService(battleMessageParser, battleMessageService);
    }

    /** 构造战斗消息服务。 */
    public BattleMessageService battleMessageService(
        EnhancedBattleSessionManager enhancedBattleSessionManager, GateServerManager gateServerManager,
        BattlePhaseDurationConfig battlePhaseDurationConfig,
        ServerConnectionManager serverConnectionManager) {
        return new BattleMessageService(
            enhancedBattleSessionManager,
            gateServerManager,
            battlePhaseDurationConfig,
            serverConnectionManager);
    }
}
