package com.gzc.just.play.last.war.common.actor;

/**
 * 跨线程命令投递方向：按三作用域契约族的「作用域对」命名，SHALL NOT 用具体线程实现名命名。
 *
 * <p>发起方 / 接收方以 {@code scope_of()} 的 process / tcpsession / battle 三作用域为主体，
 * netty 与 io 是作用域之外的边界标记（网络事件循环与订阅回调线程）。本枚举是编译期常量元数据，
 * 不声明任何层次契约、不由 DI 图构造，SHALL NOT 与网络对端枚举 {@code MessagePeer} 混用。
 */
public enum ThreadDispatchRoute {
    /** 网络事件循环 → 每连接虚拟线程（会话级入站）。 */
    NETTY_TO_TCP_SESSION("netty", "tcpsession"),
    /** 每连接虚拟线程 → 进程全局 actor。 */
    TCP_SESSION_TO_PROCESS("tcpsession", "process"),
    /** 进程全局 actor 或连接线程 → 每战斗 actor。 */
    PROCESS_TO_BATTLE("process", "battle"),
    /** 每战斗 actor → 进程全局 actor。 */
    BATTLE_TO_PROCESS("battle", "process"),
    /** 进程全局 actor → I/O 或订阅回调线程。 */
    PROCESS_TO_IO("process", "io");

    private final String fromScope;

    private final String toScope;

    ThreadDispatchRoute(String fromScope, String toScope) {
        this.fromScope = fromScope;
        this.toScope = toScope;
    }

    /**
     * 获取方向的发起方作用域名。
     *
     * @return 发起方作用域名
     */
    public String from() {
        return fromScope;
    }

    /**
     * 获取方向的接收方作用域名。
     *
     * @return 接收方作用域名
     */
    public String to() {
        return toScope;
    }
}
