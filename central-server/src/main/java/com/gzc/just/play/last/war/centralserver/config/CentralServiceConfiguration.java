package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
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

    private final CentralRuntimeComponent component = CentralRuntimeComponent.create();

    /** 构造匹配服务，初始化由装配入口显式调用。 */
    public MatchmakingService matchmakingService() {
        return component.matchmakingService();
    }

    /** 构造排行榜服务。 */
    public RankingService rankingService() {
        return component.rankingService();
    }

    /** 构造服务器状态服务。 */
    public ServerStatusService serverStatusService() {
        return component.serverStatusService();
    }

    /** 构造用户状态服务，五个依赖由构造器注入。 */
    public UserStatusService userStatusService(StatusRepository statusRepository,
        StatusCache statusCache, AsyncPersistenceManager asyncPersistenceManager,
        AiRobotNameCfgManager aiRobotNameCfgManager, CsUserCfgManager csUserCfgManager) {
        return new UserStatusService(statusRepository, statusCache, asyncPersistenceManager,
            aiRobotNameCfgManager, csUserCfgManager);
    }
}
