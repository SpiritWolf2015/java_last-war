package com.gzc.just.play.last.war.loginserver.global;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;

/**
 * 登录服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-login-global-actor-。
 *
 * <p>对齐 C++ LoginServer 的单主线程 {@code while(true){ Update(); Run(); Sleep(1); }} 主循环：
 * 无独立心跳 timer，故不配置 tick 节拍，只跑命令队列（design D7.1 / D7.3 判定 2）。
 * SDK / BS 地址等阻塞 I/O 仍由各自专用的纯 I/O 虚拟线程承担，SHALL NOT 进入本全局线程
 * （Nacos 等待最长 60s，串行化会停摆主循环）。继承基类的 {@code ProcessController} 层次契约；
 * 本类由图入口构造并持有，SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class LoginGlobalActorRuntime extends ProcessGlobalActorRuntime {

    /** 以登录服语义名构造全局 actor（无 tick 节拍）。 */
    public LoginGlobalActorRuntime() {
        super("login-global-actor");
    }
}
