package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 心跳节拍委托，替代 processHeartbeatTick 方法引用，符合 JVM 热更一文件一主体规范。
 */
public class HeartbeatTickDelegate implements LongConsumer {

    private final BattleSession session;

    /** 构造委托。 */
    public HeartbeatTickDelegate(BattleSession session) {
        this.session = session;
    }

    @Override
    public void accept(long nowMillis) {
        session.processHeartbeatTick(nowMillis);
    }
}
