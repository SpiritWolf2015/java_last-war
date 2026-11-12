package com.gzc.just.play.last.war.common.layer.tcpsession;

/**
 * TCP 会话 controller 层契约：标识每连接虚拟线程上的入站消息入口与协议适配类。
 *
 * <p>本接口为层次归属的标记接口，按 ISP 永久保持不声明任何方法；层间能力方法由角色子接口承载。
 * TCP 会话类 SHALL 只实现本套 controller / service / dao / pojo 中的一个契约，
 * 且 SHALL NOT 同时实现 Process* 或 InBattle* 任一契约。
 */
public interface TcpSessionController {
}
