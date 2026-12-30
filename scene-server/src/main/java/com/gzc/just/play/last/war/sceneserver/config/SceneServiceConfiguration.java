package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerHandler;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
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

    private final SceneServiceComponent component = SceneServiceComponent.create();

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
        return component.battleSyncAllBattleInfoService();
    }

    /** 构造 GS 消息处理器（{@code @MessageHandler}，SHALL 保持显式清单注册）。 */
    public GateServerHandler gateServerHandler(GateServerManager gateServerManager) {
        return new GateServerHandler(gateServerManager);
    }

    /** 构造战斗消息路由服务。 */
    public BattleMessageRoutingService battleMessageRoutingService(
        BattleMessageParser battleMessageParser,
        BattleMessageService battleMessageService) {
        return BattleMessageRoutingServiceComponent.create(battleMessageParser, battleMessageService)
            .battleMessageRoutingService();
    }

    /** 构造战斗消息服务。 */
    public BattleMessageService battleMessageService(
        EnhancedBattleSessionManager enhancedBattleSessionManager, GateServerManager gateServerManager,
        BattlePhaseDurationConfig battlePhaseDurationConfig,
        ServerConnectionManager serverConnectionManager) {
        return BattleMessageServiceComponent.create(enhancedBattleSessionManager, gateServerManager,
            battlePhaseDurationConfig, serverConnectionManager).battleMessageService();
    }
}
