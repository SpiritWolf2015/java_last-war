package com.gzc.just.play.last.war.sceneserver.connection;

/**
 * 注册尝试动作链在场景服进程全局 actor 线程内的窄接口：命令只依赖本接口，
 * SHALL NOT 直接依赖进程级编排服务。
 */
public interface SceneCfgSyncTryRegisterSink {

    /** 在 owner 线程内承接原 tryRegister 主体（含连接管理器调用与日志）。 */
    void tryRegisterInOwnerThread();

    /** 在 owner 线程内承接配置就绪后的 AskRegiste 发送主体。 */
    void registerInOwnerThread();
}
