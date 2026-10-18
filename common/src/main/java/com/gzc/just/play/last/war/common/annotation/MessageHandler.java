package com.gzc.just.play.last.war.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 消息处理器注解
 * 用于标记实现了SimpleMessageHandler接口的类，使其能够被自动扫描和注册
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface MessageHandler {
    /**
     * 处理器名称，可选
     */
    String name() default "";
    
    /**
     * 适用的服务器类型，可选
     */
    ServerType[] serverTypes() default {};

    /**
     * 消息的发送方，可选。与 proto 文件一一对应：
     * GCToSS -> GC，GSToSS -> GS，CSToSS -> CS，SSToCS -> SS，以此类推。
     *
     * 不同 proto 文件的 msgId 数值段是重叠的，例如 16387 同时是 GSToSS.ReportGCMsg、
     * CSToSS.NotifyUserInfo 与 GCToSS.AskMoveDir；8195 同时是 GSToCS.ReportGCMsg 与
     * SSToCS.ReportBattleFinished。只按 msgId 单一索引必然互相覆盖，必须按发送方分表。
     */
    MessagePeer peer() default MessagePeer.GS;

    /**
     * 服务器类型枚举
     */
    enum ServerType {
        GATE_SERVER,
        LOGIN_SERVER,
        BALANCE_SERVER,
        CENTRAL_SERVER,
        SCENE_SERVER,
        ROBOT_CLIENT
    }

    /**
     * 消息发送方枚举。取值与 proto 文件的发送方前缀一一对应（GCTo* / GSTo* / CSTo* / SSTo* / BSTo* / LSTo*）。
     */
    enum MessagePeer {
        /** Unity / 机器人客户端 */
        GC,
        /** GateServer */
        GS,
        /** CentralServer */
        CS,
        /** SceneServer */
        SS,
        /** BalanceServer */
        BS,
        /** LoginServer */
        LS
    }
}