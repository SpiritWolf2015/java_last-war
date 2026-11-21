package com.gzc.just.play.last.war.centralserver.bootstrap;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;

/** 匹配定时任务，替代 registerPeriodicTask 的方法引用（JVM 热更 H2）。 */
public class ProcessMatchingTask implements Runnable {

    private final MatchmakingService matchmakingService;

    /** 构造任务。 */
    public ProcessMatchingTask(MatchmakingService matchmakingService) {
        this.matchmakingService = matchmakingService;
    }

    @Override
    public void run() {
        matchmakingService.processMatching();
    }
}
