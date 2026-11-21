package com.gzc.just.play.last.war.common.annotation;

/** 消息发送方枚举，取值与 proto 文件的发送方前缀一一对应。 */
public enum MessagePeer {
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
