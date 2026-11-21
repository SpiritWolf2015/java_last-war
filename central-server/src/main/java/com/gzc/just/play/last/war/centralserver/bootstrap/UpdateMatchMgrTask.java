package com.gzc.just.play.last.war.centralserver.bootstrap;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;

/** 匹配管理器更新定时任务，替代 registerPeriodicTask 的方法引用（JVM 热更 H2）。 */
public class UpdateMatchMgrTask implements Runnable {

    private final MatchmakingService matchmakingService;

    /** 构造任务。 */
    public UpdateMatchMgrTask(MatchmakingService matchmakingService) {
        this.matchmakingService = matchmakingService;
    }

    @Override
    public void run() {
        matchmakingService.updateMatchMgr();
    }
}
