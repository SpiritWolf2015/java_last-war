package com.gzc.just.play.last.war.common.actor;

/**
 * 进程级框架状态的单 owner 命令通道窄接口，不带四层契约标记。
 *
 * <p>进程级 service 只依赖本接口，SHALL NOT 以字段持有 {@code ProcessController}；
 * 外部线程 SHALL 只经 {@link #submit} 投递具名命令，由通道唯一的虚拟线程串行读写状态。
 * 收敛 common / robot-client 框架层真实跨线程边界时复用本接口，SHALL NOT 新增并发结构。
 */
public interface ProcessStateChannel {

    /** 启动唯一的 owner 线程；重复启动返回 false。 */
    boolean start();

    /**
     * 声明通信方向后投递一条命令。
     *
     * @param route 跨线程投递方向
     * @param command 待执行命令
     * @return 成功入队返回 true
     */
    boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command);

    /** 停止 owner 线程，由装配入口关闭时显式调用。 */
    void shutdown();
}
