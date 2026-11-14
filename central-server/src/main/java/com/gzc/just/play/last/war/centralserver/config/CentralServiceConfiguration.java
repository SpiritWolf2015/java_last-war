package com.gzc.just.play.last.war.centralserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;

/**
 * 中心服 service 层的显式 bean 清单：替代业务类上的构造型注解扫描（8.2d-2-3 第二子批）。
 *
 * <p>bean 名沿用原 {@code @Service("central-...")} 显式名，SHALL NOT 改名；
 * {@code @Value} / {@code @PostConstruct} 仍由 Spring 对 {@code @Bean} 返回对象处理，
 * 构造器注入收敛留后续子批，SHALL NOT 引入双轨入口。
 */
@Configuration
public class CentralServiceConfiguration {

    /** 构造匹配服务（{@code @Value} 与 {@code @PostConstruct} 由容器处理）。 */
    @Bean("central-matchmakingService")
    public MatchmakingService matchmakingService() {
        return new MatchmakingService();
    }

    /** 构造排行榜服务。 */
    @Bean("central-rankingService")
    public RankingService rankingService() {
        return new RankingService();
    }

    /** 构造服务器状态服务。 */
    @Bean("central-serverStatusService")
    public ServerStatusService serverStatusService() {
        return new ServerStatusService();
    }

    /** 构造用户状态服务，三个依赖由构造器注入。 */
    @Bean("userStatusService")
    public UserStatusService userStatusService(StatusRepository statusRepository,
        StatusCache statusCache, AsyncPersistenceManager asyncPersistenceManager) {
        return new UserStatusService(statusRepository, statusCache, asyncPersistenceManager);
    }
}
