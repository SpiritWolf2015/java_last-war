package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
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

/**
 * 场景服 handler 包的显式 bean 清单（8.2d-2-3f 第四子批）。
 *
 * <p>33 个类均无 {@code @Conditional} / {@code @Profile}；2 个带参构造器由
 * {@code @Bean} 方法参数注入，其余 39 处 {@code @Autowired} 仍由 Spring 对
 * {@code @Bean} 返回对象处理。类仍是 Spring bean，contribution 的
 * {@code List<SimpleMessageHandler>} 收集不变，注册链不断；{@code ReportGCMsgHandler}
 * 沿用 {@code sceneReportGCMsgHandler} 显式 bean 名与 central 侧错开，SHALL NOT 改名。
 */
@Configuration
public class SceneHandlerConfiguration {

    /** 构造进入战斗处理器（注入增强会话管理器）。 */
    @Bean
    public AskEnterBattleHandler askEnterBattleHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new AskEnterBattleHandler(enhancedBattleSessionManager);
    }

    /** 构造选择英雄处理器。 */
    @Bean
    public AskSelectHeroHandler askSelectHeroHandler() {
        return new AskSelectHeroHandler();
    }

    /** 构造尝试选择英雄处理器。 */
    @Bean
    public AskTrySelectHeroHandler askTrySelectHeroHandler() {
        return new AskTrySelectHeroHandler();
    }

    /** 构造创建战斗处理器（原用全限定名 {@code @Component}）。 */
    @Bean
    public CreateBattleHandler createBattleHandler() {
        return new CreateBattleHandler();
    }

    /** 构造战斗结束响应处理器。 */
    @Bean
    public FinishBattleResponseHandler finishBattleResponseHandler() {
        return new FinishBattleResponseHandler();
    }

    /** 构造 GS 用户离线处理器。 */
    @Bean
    public GSUserOfflineHandler gsUserOfflineHandler() {
        return new GSUserOfflineHandler();
    }

    /** 构造道具配置下发处理器。 */
    @Bean
    public NotifyGoodsCfgListHandler notifyGoodsCfgListHandler() {
        return new NotifyGoodsCfgListHandler();
    }

    /** 构造英雄配置下发处理器。 */
    @Bean
    public NotifyHeroCfgListHandler notifyHeroCfgListHandler() {
        return new NotifyHeroCfgListHandler();
    }

    /** 构造 NPC 配置下发处理器。 */
    @Bean
    public NotifyNPCCfgListHandler notifyNpcCfgListHandler() {
        return new NotifyNPCCfgListHandler();
    }

    /** 构造新技能配置下发处理器。 */
    @Bean
    public NotifyNewSkillCfgListHandler notifyNewSkillCfgListHandler() {
        return new NotifyNewSkillCfgListHandler();
    }

    /** 构造 OB 用户处理器。 */
    @Bean
    public NotifyOBUserHandler notifyObUserHandler() {
        return new NotifyOBUserHandler();
    }

    /** 构造嗜血被动配置下发处理器。 */
    @Bean
    public NotifyPassitiveEffectBloodSeekCfgListHandler notifyPassitiveEffectBloodSeekCfgListHandler() {
        return new NotifyPassitiveEffectBloodSeekCfgListHandler();
    }

    /** 构造反弹被动配置下发处理器。 */
    @Bean
    public NotifyPassitiveEffectReboundCfgListHandler notifyPassitiveEffectReboundCfgListHandler() {
        return new NotifyPassitiveEffectReboundCfgListHandler();
    }

    /** 构造复活被动配置下发处理器。 */
    @Bean
    public NotifyPassitiveEffectReliveCfgListHandler notifyPassitiveEffectReliveCfgListHandler() {
        return new NotifyPassitiveEffectReliveCfgListHandler();
    }

    /** 构造被动技能配置下发处理器。 */
    @Bean
    public NotifyPassitiveSkillCfgListHandler notifyPassitiveSkillCfgListHandler() {
        return new NotifyPassitiveSkillCfgListHandler();
    }

    /** 构造机器人 AI 配置下发处理器。 */
    @Bean
    public NotifyRobotAICfgListHandler notifyRobotAiCfgListHandler() {
        return new NotifyRobotAICfgListHandler();
    }

    /** 构造机器人 AI 路径配置下发处理器。 */
    @Bean
    public NotifyRobotAIPathCfgListHandler notifyRobotAiPathCfgListHandler() {
        return new NotifyRobotAIPathCfgListHandler();
    }

    /** 构造场景服开关下发处理器。 */
    @Bean
    public NotifySSGameSwitchHandler notifySsGameSwitchHandler() {
        return new NotifySSGameSwitchHandler();
    }

    /** 构造商店配置下发处理器（注入商店配置管理器）。 */
    @Bean
    public NotifyShopCfgListHandler notifyShopCfgListHandler(ShopConfigManager shopConfigManager) {
        return new NotifyShopCfgListHandler(shopConfigManager);
    }

    /** 构造技能模型账户配置下发处理器。 */
    @Bean
    public NotifySkillModelAccountCfgCfgListHandler notifySkillModelAccountCfgCfgListHandler() {
        return new NotifySkillModelAccountCfgCfgListHandler();
    }

    /** 构造技能模型 buf 配置下发处理器。 */
    @Bean
    public NotifySkillModelBufCfgListHandler notifySkillModelBufCfgListHandler() {
        return new NotifySkillModelBufCfgListHandler();
    }

    /** 构造技能模型 emit 配置下发处理器。 */
    @Bean
    public NotifySkillModelEmitCfgListHandler notifySkillModelEmitCfgListHandler() {
        return new NotifySkillModelEmitCfgListHandler();
    }

    /** 构造技能模型 leading 配置下发处理器。 */
    @Bean
    public NotifySkillModelLeadingCfgListHandler notifySkillModelLeadingCfgListHandler() {
        return new NotifySkillModelLeadingCfgListHandler();
    }

    /** 构造技能模型 link 配置下发处理器。 */
    @Bean
    public NotifySkillModelLinkCfgListHandler notifySkillModelLinkCfgListHandler() {
        return new NotifySkillModelLinkCfgListHandler();
    }

    /** 构造技能模型 move 配置下发处理器。 */
    @Bean
    public NotifySkillModelMoveCfgListHandler notifySkillModelMoveCfgListHandler() {
        return new NotifySkillModelMoveCfgListHandler();
    }

    /** 构造技能模型 purification 配置下发处理器。 */
    @Bean
    public NotifySkillModelPurificationCfgListHandler notifySkillModelPurificationCfgListHandler() {
        return new NotifySkillModelPurificationCfgListHandler();
    }

    /** 构造技能模型 range 配置下发处理器。 */
    @Bean
    public NotifySkillModelRangeCfgListHandler notifySkillModelRangeCfgListHandler() {
        return new NotifySkillModelRangeCfgListHandler();
    }

    /** 构造技能模型 summon 配置下发处理器。 */
    @Bean
    public NotifySkillModelSummonCfgListHandler notifySkillModelSummonCfgListHandler() {
        return new NotifySkillModelSummonCfgListHandler();
    }

    /** 构造技能模型 switch 配置下发处理器。 */
    @Bean
    public NotifySkillModelSwitchCfgListHandler notifySkillModelSwitchCfgListHandler() {
        return new NotifySkillModelSwitchCfgListHandler();
    }

    /** 构造用户网络信息变更处理器。 */
    @Bean
    public NotifyUserNetInfoChangeHandler notifyUserNetInfoChangeHandler() {
        return new NotifyUserNetInfoChangeHandler();
    }

    /** 构造用户离线处理器。 */
    @Bean
    public NotifyUserOfflineHandler notifyUserOfflineHandler() {
        return new NotifyUserOfflineHandler();
    }

    /** 构造用户上线处理器。 */
    @Bean
    public NotifyUserOnlineHandler notifyUserOnlineHandler() {
        return new NotifyUserOnlineHandler();
    }

    /** 构造 GC 消息上报处理器（沿用 sceneReportGCMsgHandler 显式 bean 名）。 */
    @Bean("sceneReportGCMsgHandler")
    public ReportGCMsgHandler reportGCMsgHandler() {
        return new ReportGCMsgHandler();
    }

    /** 构造 GS→SS 心跳处理器。 */
    @Bean
    public GsToSsHeartbeatHandler gsToSsHeartbeatHandler() {
        return new GsToSsHeartbeatHandler();
    }
}
