package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.handler.AskEnterBattleHandler;
import com.gzc.just.play.last.war.sceneserver.handler.AskSelectHeroHandler;
import com.gzc.just.play.last.war.sceneserver.handler.AskTrySelectHeroHandler;
import com.gzc.just.play.last.war.sceneserver.handler.CreateBattleHandler;
import com.gzc.just.play.last.war.sceneserver.handler.FinishBattleResponseHandler;
import com.gzc.just.play.last.war.sceneserver.handler.GSUserOfflineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.GsToSsHeartbeatHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyGoodsCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyHeroCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyNPCCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyNewSkillCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyOBUserHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectBloodSeekCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectReboundCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectReliveCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveSkillCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyRobotAICfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyRobotAIPathCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySSGameSwitchHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyShopCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelAccountCfgCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelBufCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelEmitCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelLeadingCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelLinkCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelMoveCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelPurificationCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelRangeCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelSummonCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelSwitchCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserNetInfoChangeHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserOfflineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserOnlineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.ReportGCMsgHandler;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService;

/**
 * 场景服 handler 包的显式 bean 清单（8.2d-2-3f 第四子批）。
 *
 * <p>33 个类均由本清单的工厂方法按依赖参数构造注入，字段上 SHALL NOT 残留
 * {@code @Inject}；无参构造仅兼容历史测试反射注入。contribution 的
 * {@code List<SimpleMessageHandler>} 收集不变，注册链不断；{@code ReportGCMsgHandler}
 * 沿用 {@code sceneReportGCMsgHandler} 显式 bean 名与 central 侧错开，SHALL NOT 改名。
 */
public class SceneHandlerConfiguration {

    /** 构造进入战斗处理器（注入增强会话管理器）。 */
    public AskEnterBattleHandler askEnterBattleHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new AskEnterBattleHandler(enhancedBattleSessionManager);
    }

    /** 构造选择英雄处理器，注入增强会话管理器。 */
    public AskSelectHeroHandler askSelectHeroHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new AskSelectHeroHandler(enhancedBattleSessionManager);
    }

    /** 构造尝试选择英雄处理器。 */
    public AskTrySelectHeroHandler askTrySelectHeroHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new AskTrySelectHeroHandler(enhancedBattleSessionManager);
    }

    /** 构造创建战斗处理器（原用全限定名 {@code @Component}）。 */
    public CreateBattleHandler createBattleHandler(BattleMessageRoutingService battleMessageRoutingService) {
        return new CreateBattleHandler(battleMessageRoutingService);
    }

    /** 构造战斗结束响应处理器。 */
    public FinishBattleResponseHandler finishBattleResponseHandler() {
        return new FinishBattleResponseHandler();
    }

    /** 构造 GS 用户离线处理器。 */
    public GSUserOfflineHandler gsUserOfflineHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager) {
        return new GSUserOfflineHandler(enhancedBattleSessionManager, gateServerManager);
    }

    /** 构造道具配置下发处理器。 */
    public NotifyGoodsCfgListHandler notifyGoodsCfgListHandler(
        UnitConfigManager unitConfigManager,
        SkillConfigManager skillConfigManager) {
        return new NotifyGoodsCfgListHandler(unitConfigManager, skillConfigManager);
    }

    /** 构造英雄配置下发处理器。 */
    public NotifyHeroCfgListHandler notifyHeroCfgListHandler(
        UnitConfigManager unitConfigManager,
        SkillConfigManager skillConfigManager) {
        return new NotifyHeroCfgListHandler(unitConfigManager, skillConfigManager);
    }

    /** 构造 NPC 配置下发处理器。 */
    public NotifyNPCCfgListHandler notifyNpcCfgListHandler(
        UnitConfigManager unitConfigManager,
        SkillConfigManager skillConfigManager) {
        return new NotifyNPCCfgListHandler(unitConfigManager, skillConfigManager);
    }

    /** 构造新技能配置下发处理器。 */
    public NotifyNewSkillCfgListHandler notifyNewSkillCfgListHandler(SkillConfigManager skillConfigManager) {
        return new NotifyNewSkillCfgListHandler(skillConfigManager);
    }

    /** 构造 OB 用户处理器。 */
    public NotifyOBUserHandler notifyObUserHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new NotifyOBUserHandler(enhancedBattleSessionManager);
    }

    /** 构造嗜血被动配置下发处理器。 */
    public NotifyPassitiveEffectBloodSeekCfgListHandler notifyPassitiveEffectBloodSeekCfgListHandler(
        SkillConfigManager skillConfigManager,
        PassiveSkillConfigManager passiveSkillConfigManager) {
        return new NotifyPassitiveEffectBloodSeekCfgListHandler(skillConfigManager, passiveSkillConfigManager);
    }

    /** 构造反弹被动配置下发处理器。 */
    public NotifyPassitiveEffectReboundCfgListHandler notifyPassitiveEffectReboundCfgListHandler(
        SkillConfigManager skillConfigManager,
        PassiveSkillConfigManager passiveSkillConfigManager) {
        return new NotifyPassitiveEffectReboundCfgListHandler(skillConfigManager, passiveSkillConfigManager);
    }

    /** 构造复活被动配置下发处理器。 */
    public NotifyPassitiveEffectReliveCfgListHandler notifyPassitiveEffectReliveCfgListHandler(
        SkillConfigManager skillConfigManager,
        PassiveSkillConfigManager passiveSkillConfigManager) {
        return new NotifyPassitiveEffectReliveCfgListHandler(skillConfigManager, passiveSkillConfigManager);
    }

    /** 构造被动技能配置下发处理器。 */
    public NotifyPassitiveSkillCfgListHandler notifyPassitiveSkillCfgListHandler(
        SkillConfigManager skillConfigManager,
        PassiveSkillConfigManager passiveSkillConfigManager) {
        return new NotifyPassitiveSkillCfgListHandler(skillConfigManager, passiveSkillConfigManager);
    }

    /** 构造机器人 AI 配置下发处理器。 */
    public NotifyRobotAICfgListHandler notifyRobotAiCfgListHandler(
        SkillConfigManager skillConfigManager,
        RobotAiConfigManager robotAiConfigManager) {
        return new NotifyRobotAICfgListHandler(skillConfigManager, robotAiConfigManager);
    }

    /** 构造机器人 AI 路径配置下发处理器。 */
    public NotifyRobotAIPathCfgListHandler notifyRobotAiPathCfgListHandler(
        SkillConfigManager skillConfigManager,
        RobotAiConfigManager robotAiConfigManager) {
        return new NotifyRobotAIPathCfgListHandler(skillConfigManager, robotAiConfigManager);
    }

    /** 构造场景服开关下发处理器。 */
    public NotifySSGameSwitchHandler notifySsGameSwitchHandler(SceneFunctionSwitchManager functionSwitch) {
        return new NotifySSGameSwitchHandler(functionSwitch);
    }

    /** 构造商店配置下发处理器（注入商店配置管理器）。 */
    public NotifyShopCfgListHandler notifyShopCfgListHandler(ShopConfigManager shopConfigManager) {
        return new NotifyShopCfgListHandler(shopConfigManager);
    }

    /** 构造技能模型账户配置下发处理器。 */
    public NotifySkillModelAccountCfgCfgListHandler notifySkillModelAccountCfgCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelAccountCfgCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 buf 配置下发处理器。 */
    public NotifySkillModelBufCfgListHandler notifySkillModelBufCfgListHandler(SkillConfigManager skillConfigManager) {
        return new NotifySkillModelBufCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 emit 配置下发处理器。 */
    public NotifySkillModelEmitCfgListHandler notifySkillModelEmitCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelEmitCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 leading 配置下发处理器。 */
    public NotifySkillModelLeadingCfgListHandler notifySkillModelLeadingCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelLeadingCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 link 配置下发处理器。 */
    public NotifySkillModelLinkCfgListHandler notifySkillModelLinkCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelLinkCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 move 配置下发处理器。 */
    public NotifySkillModelMoveCfgListHandler notifySkillModelMoveCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelMoveCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 purification 配置下发处理器。 */
    public NotifySkillModelPurificationCfgListHandler notifySkillModelPurificationCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelPurificationCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 range 配置下发处理器。 */
    public NotifySkillModelRangeCfgListHandler notifySkillModelRangeCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelRangeCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 summon 配置下发处理器。 */
    public NotifySkillModelSummonCfgListHandler notifySkillModelSummonCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelSummonCfgListHandler(skillConfigManager);
    }

    /** 构造技能模型 switch 配置下发处理器。 */
    public NotifySkillModelSwitchCfgListHandler notifySkillModelSwitchCfgListHandler(
        SkillConfigManager skillConfigManager) {
        return new NotifySkillModelSwitchCfgListHandler(skillConfigManager);
    }

    /** 构造用户网络信息变更处理器。 */
    public NotifyUserNetInfoChangeHandler notifyUserNetInfoChangeHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new NotifyUserNetInfoChangeHandler(enhancedBattleSessionManager);
    }

    /** 构造用户离线处理器。 */
    public NotifyUserOfflineHandler notifyUserOfflineHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new NotifyUserOfflineHandler(enhancedBattleSessionManager);
    }

    /** 构造用户上线处理器。 */
    public NotifyUserOnlineHandler notifyUserOnlineHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new NotifyUserOnlineHandler(enhancedBattleSessionManager);
    }

    /** 构造 GC 消息上报处理器（沿用 sceneReportGCMsgHandler 显式 bean 名）。 */
    public ReportGCMsgHandler reportGCMsgHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager) {
        return new ReportGCMsgHandler(enhancedBattleSessionManager, gateServerManager);
    }

    /** 构造 GS→SS 心跳处理器。 */
    public GsToSsHeartbeatHandler gsToSsHeartbeatHandler() {
        return new GsToSsHeartbeatHandler();
    }
}
