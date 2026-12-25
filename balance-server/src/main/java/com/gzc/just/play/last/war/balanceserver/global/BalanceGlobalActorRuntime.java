package com.gzc.just.play.last.war.balanceserver.global;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;

/**
 * 平衡服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-balance-global-actor-。
 *
 * <p>对齐 C++ BalanceServer 的单主线程 {@code while(true){ Update(); Sleep(1); }} 主循环：
 * 无独立心跳 timer，故不配置 tick 节拍，只跑命令队列（design D7.1 / D7.3 判定 2）。
 * 继承基类的 {@code ProcessController} 层次契约；本类由图入口构造并持有，
 * SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class BalanceGlobalActorRuntime extends ProcessGlobalActorRuntime
    implements GlobalActorCommandSink {

    /** 以平衡服语义名构造全局 actor（无 tick 节拍）。 */
    public BalanceGlobalActorRuntime() {
        super("balance-global-actor");
    }
}
