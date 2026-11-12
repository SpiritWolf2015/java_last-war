package com.gzc.just.play.last.war.common.layer.process;

/**
 * 进程级 dao 层契约：标识进程级状态仓储类（注册表、连接表、命令队列等内存仓储）。
 *
 * <p>本接口为层次归属的标记接口，按 ISP 永久保持不声明任何方法；层间能力方法由角色子接口承载。
 * 进程级类 SHALL 只实现本套 controller / service / dao / pojo 中的一个契约，
 * 且 SHALL NOT 同时实现 TcpSession* 或 InBattle* 任一契约。
 */
public interface ProcessDao {
}
