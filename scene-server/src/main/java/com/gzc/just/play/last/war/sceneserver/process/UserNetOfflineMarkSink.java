package com.gzc.just.play.last.war.sceneserver.process;

/**
 * 离线标记投递在进程全局 actor 线程内的窄接口：命令只依赖本接口。
 */
public interface UserNetOfflineMarkSink {

    /** 在 owner 线程内把离线标记投递给目标战斗线程。 */
    void markBattleUserOfflineInOwnerThread(long guid);
}
