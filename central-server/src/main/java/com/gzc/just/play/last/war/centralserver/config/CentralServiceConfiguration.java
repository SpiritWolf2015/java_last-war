package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;

/**
 * 中心服 service 层的显式工厂清单：替代业务类上的构造型注解扫描（8.2d-2-3 第二子批）。
 *
 * <p>bean 名沿用原显式名，SHALL NOT 改名；三个服务由 {@code CentralRuntimeComponent}
 * 子图 provision 转发，其余业务服务由 {@code CentralBusinessComponent} 构造，
 * 生命周期由启动壳显式 init/close 调用，SHALL NOT 依赖容器回调。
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

}
