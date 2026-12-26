package com.gzc.just.play.last.war.common.actor;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 投递方向一致性校验器：只校验方向是否声明、发起方作用域是否与按包路径判定的作用域相符，
 * 不持有任何运行态，SHALL NOT 引入锁 / volatile / 原子类 / 并发容器。
 *
 * <p>方向判定用 if-else 逐值比较，SHALL NOT 用 switch 语法或 lambda 分派表（H2/H3）。
 */
public class ThreadRouteValidator implements ProcessService {

    /** 构造方向校验器（无状态）。 */
    public ThreadRouteValidator() {
    }

    /**
     * 判断方向是否为已声明的枚举取值。
     *
     * @param route 待校验方向
     * @return 是已声明取值返回 true
     */
    public boolean isDeclared(ThreadDispatchRoute route) {
        if (route == null) {
            return false;
        }
        return route == ThreadDispatchRoute.NETTY_TO_TCP_SESSION
            || route == ThreadDispatchRoute.TCP_SESSION_TO_PROCESS
            || route == ThreadDispatchRoute.PROCESS_TO_BATTLE
            || route == ThreadDispatchRoute.BATTLE_TO_PROCESS
            || route == ThreadDispatchRoute.PROCESS_TO_IO;
    }

    /**
     * 判断方向发起方作用域是否与按模块 / 包路径判定的作用域一致。
     *
     * @param route 待校验方向
     * @param scope {@code scope_of()} 判定的作用域（process / tcpsession / battle）
     * @return 一致返回 true
     */
    public boolean matchesFromScope(ThreadDispatchRoute route, String scope) {
        if (route == null || scope == null) {
            return false;
        }
        return normalize(route.from()).equals(scope);
    }

    /** 把 netty / io 边界归一到 scope_of() 的三作用域口径。 */
    private String normalize(String scope) {
        if ("netty".equals(scope)) {
            return "tcpsession";
        }
        if ("io".equals(scope)) {
            return "process";
        }
        return scope;
    }
}
