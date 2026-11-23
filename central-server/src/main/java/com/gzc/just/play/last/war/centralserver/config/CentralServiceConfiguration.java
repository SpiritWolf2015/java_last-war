package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;

/**
 * 中心服 service 层的显式工厂清单：替代业务类上的构造型注解扫描（8.2d-2-3 第二子批）。
 *
 * <p>bean 名沿用原显式名，SHALL NOT 改名；构造参数由 {@code CentralRuntimeBootstrap}
 * 显式传入，生命周期由启动壳显式 init/close 调用，SHALL NOT 依赖容器回调。
 */
public class CentralServiceConfiguration {

    /** 构造匹配服务（{@code @Value} 与 {@code @PostConstruct} 由容器处理）。 */
    public MatchmakingService matchmakingService() {
        return new MatchmakingService();
    }

    /** 构造排行榜服务。 */
    public RankingService rankingService() {
        return new RankingService();
    }

    /** 构造服务器状态服务。 */
    public ServerStatusService serverStatusService() {
        return new ServerStatusService();
    }

    /** 构造用户状态服务，三个依赖由构造器注入。 */
    public UserStatusService userStatusService(StatusRepository statusRepository,
        StatusCache statusCache, AsyncPersistenceManager asyncPersistenceManager) {
        return new UserStatusService(statusRepository, statusCache, asyncPersistenceManager);
    }
}
