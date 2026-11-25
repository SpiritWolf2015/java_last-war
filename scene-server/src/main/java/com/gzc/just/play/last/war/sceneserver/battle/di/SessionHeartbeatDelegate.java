package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 心跳节拍委托：把 owner 线程 100ms 心跳 tick 转交本场 BattleSession 的 processHeartbeatTick。
 *
 * <p>以具名顶层类替代 processHeartbeatTick 方法引用，符合 JVM 热更一文件一主体规范。
 * 2026-11-25 由 HeartbeatTickDelegate 改名，消除与 battle/manager 侧同名类的歧义；
 * 本类处于 dispatcher 到 session 链路环节，与 BattlePhaseHeartbeatDelegate 职责不同。
 */
public class SessionHeartbeatDelegate implements LongConsumer {

    private final BattleSession session;

    /** 构造委托。 */
    public SessionHeartbeatDelegate(BattleSession session) {
        this.session = session;
    }

    @Override
    public void accept(long nowMillis) {
        session.processHeartbeatTick(nowMillis);
    }
}
