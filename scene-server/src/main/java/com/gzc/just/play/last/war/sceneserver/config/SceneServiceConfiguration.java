package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerHandler;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;

/**
 * 场景服业务服务的显式 bean 清单（8.2d-2-3f 第二子批）。
 *
 * <p>9 个类均无参构造、无 {@code @Conditional} / {@code @Profile} / {@code @Value}；
 * 去 Spring 后 27 处 {@code @Autowired} 无注入来源，登记后续 change 补构造注入（见决策 10），
 * SHALL NOT 引入双轨入口。`GateServerHandler` 是 {@code @MessageHandler}，
 * 由清单注册后仍被 {@code List<SimpleMessageHandler>} 收集，注册链不断。
 */
public class SceneServiceConfiguration {

    /** 构造战斗计算应用服务。 */
    public BattleCombatAppService battleCombatAppService() {
        return new BattleCombatAppService();
    }

    /** 构造入场应用服务。 */
    public BattleEntryAppService battleEntryAppService() {
        return new BattleEntryAppService();
    }

    /** 构造阶段应用服务。 */
    public BattlePhaseAppService battlePhaseAppService() {
        return new BattlePhaseAppService();
    }

    /** 构造战斗服务（被图入口 / seed 注入，SHALL 保持 bean 形态）。 */
    public BattleService battleService() {
        return new BattleService();
    }

    /** 构造全量战报同步服务。 */
    public BattleSyncAllBattleInfoService battleSyncAllBattleInfoService() {
        return new BattleSyncAllBattleInfoService();
    }

    /** 构造战斗命令执行器。 */
    public BattleCommandExecutor battleCommandExecutor() {
        return new BattleCommandExecutor();
    }

    /** 构造 GS 消息处理器（{@code @MessageHandler}，SHALL 保持显式清单注册）。 */
    public GateServerHandler gateServerHandler() {
        return new GateServerHandler();
    }

    /** 构造战斗消息路由服务。 */
    public BattleMessageRoutingService battleMessageRoutingService() {
        return new BattleMessageRoutingService();
    }

    /** 构造战斗消息服务。 */
    public BattleMessageService battleMessageService() {
        return new BattleMessageService();
    }
}
