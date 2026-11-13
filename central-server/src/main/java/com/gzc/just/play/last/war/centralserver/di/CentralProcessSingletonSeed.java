package com.gzc.just.play.last.war.centralserver.di;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服进程级单例的显式集合：由启动壳在构造期一次性打包，
 * 经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>沿用批次 7 的 seed 过渡态：业务类注解清除留 8.2d，本轮先把配置值、外部连接
 * 基础设施对象与现有进程级业务单例显式列出。central pom 未声明 lombok，故用显式构造器
 * 与 getter 代替模板的 {@code @Getter @RequiredArgsConstructor}；语义与
 * scene / balance / login / robot / gate 模板一致。SHALL NOT 提供按类型查询的全局入口，
 * SHALL NOT 在装配期回填字段。
 */
public final class CentralProcessSingletonSeed {

    private final CentralServerConfig config;

    private final ServerConnectionManager serverConnectionManager;

    private final MatchmakingService matchmakingService;

    private final BattleManager battleManager;

    /**
     * 构造进程级单例显式集合。
     *
     * @param config 中心服配置值对象
     * @param serverConnectionManager 中心服角色专属的服务器间连接管理器
     * @param matchmakingService 匹配业务状态中心
     * @param battleManager 战斗业务状态中心
     */
    public CentralProcessSingletonSeed(CentralServerConfig config,
        ServerConnectionManager serverConnectionManager, MatchmakingService matchmakingService,
        BattleManager battleManager) {
        this.config = config;
        this.serverConnectionManager = serverConnectionManager;
        this.matchmakingService = matchmakingService;
        this.battleManager = battleManager;
    }

    /**
     * 获取中心服配置值对象。
     *
     * @return 中心服配置值对象
     */
    public CentralServerConfig getConfig() {
        return config;
    }

    /**
     * 获取中心服角色专属的服务器间连接管理器。
     *
     * @return 服务器间连接管理器
     */
    public ServerConnectionManager getServerConnectionManager() {
        return serverConnectionManager;
    }

    /**
     * 获取匹配业务状态中心。
     *
     * @return 匹配业务状态中心
     */
    public MatchmakingService getMatchmakingService() {
        return matchmakingService;
    }

    /**
     * 获取战斗业务状态中心。
     *
     * @return 战斗业务状态中心
     */
    public BattleManager getBattleManager() {
        return battleManager;
    }
}
