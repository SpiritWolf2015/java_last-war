package com.gzc.just.play.last.war.centralserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService;
import com.gzc.just.play.last.war.centralserver.handler.CreateBattleResponseHandler;
import com.gzc.just.play.last.war.centralserver.handler.FinishBattleHandler;
import com.gzc.just.play.last.war.centralserver.handler.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.MatchmakingHandler;
import com.gzc.just.play.last.war.centralserver.handler.RankingHandler;
import com.gzc.just.play.last.war.centralserver.handler.ReportGCMsgHandler;
import com.gzc.just.play.last.war.centralserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskAllCfgListHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskRegisteHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.SyncAllBattleInfoHandler;
import com.gzc.just.play.last.war.centralserver.handler.UserMessageHandler;

/**
 * 中心服 handler 的显式 bean 清单：替代业务类上的构造型注解扫描（8.2d-2-3 试点）。
 *
 * <p>bean 名沿用原 {@code @Component("central-...")} 显式名，与 scene / balance 的
 * 同名类在 all-in-one 中错开，SHALL NOT 改名；{@code @Autowired} / {@code @Value} /
 * {@code @PostConstruct} 仍由 Spring 对 {@code @Bean} 返回对象处理，
 * 构造器注入收敛留后续子批，SHALL NOT 引入双轨入口。
 */
@Configuration
public class CentralHandlerConfiguration {

    /** 构造 CreateBattleResponse 处理器。 */
    @Bean("central-createBattleResponseHandler")
    public CreateBattleResponseHandler createBattleResponseHandler() {
        return new CreateBattleResponseHandler();
    }

    /** 构造 FinishBattle 处理器。 */
    @Bean("central-finishBattleHandler")
    public FinishBattleHandler finishBattleHandler() {
        return new FinishBattleHandler();
    }

    /** 构造 Matchmaking 处理器。 */
    @Bean("central-matchmakingHandler")
    public MatchmakingHandler matchmakingHandler() {
        return new MatchmakingHandler();
    }

    /** 构造 Ranking 处理器。 */
    @Bean("central-rankingHandler")
    public RankingHandler rankingHandler() {
        return new RankingHandler();
    }

    /** 构造 ReportGCMsg 处理器（历史 bean 名无连字符）。 */
    @Bean("centralReportGCMsgHandler")
    public ReportGCMsgHandler reportGCMsgHandler() {
        return new ReportGCMsgHandler();
    }

    /** 构造 ServerStatus 处理器。 */
    @Bean("central-serverStatusHandler")
    public ServerStatusHandler serverStatusHandler() {
        return new ServerStatusHandler();
    }

    /** 构造 SsAskAllCfgList 处理器，注入配置下发服务。 */
    @Bean
    public SsAskAllCfgListHandler ssAskAllCfgListHandler(CsCfgFanoutService fanoutService) {
        return new SsAskAllCfgListHandler(fanoutService);
    }

    /** 构造 SsAskRegiste 处理器。 */
    @Bean
    public SsAskRegisteHandler ssAskRegisteHandler() {
        return new SsAskRegisteHandler();
    }

    /** 构造 SyncAllBattleInfo 处理器。 */
    @Bean("central-syncAllBattleInfoHandler")
    public SyncAllBattleInfoHandler syncAllBattleInfoHandler() {
        return new SyncAllBattleInfoHandler();
    }

    /** 构造 UserMessage 处理器。 */
    @Bean("central-userMessageHandler")
    public UserMessageHandler userMessageHandler() {
        return new UserMessageHandler();
    }

    /** 构造 GS→CS 心跳处理器。 */
    @Bean
    public GsToCsHeartbeatHandler gsToCsHeartbeatHandler() {
        return new GsToCsHeartbeatHandler();
    }

    /** 构造 SS→CS 心跳处理器。 */
    @Bean
    public SsToCsHeartbeatHandler ssToCsHeartbeatHandler() {
        return new SsToCsHeartbeatHandler();
    }
}
