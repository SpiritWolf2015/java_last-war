package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;

/**
 * 心跳阶段推进委托：把 owner 线程 100ms 心跳 tick 转交本场 BattleHeartbeatTickSystem.tick。
 *
 * <p>以具名顶层类替代 tick 方法引用，符合 JVM 热更一文件一主体规范。
 * 2026-11-25 由 HeartbeatTickDelegate 改名，消除与 battle/di 侧同名类的歧义；
 * 本类处于 session 到阶段推进系统链路环节，与 SessionHeartbeatDelegate 职责不同。
 */
public class BattlePhaseHeartbeatDelegate implements LongConsumer {

    private final BattleHeartbeatTickSystem system;

    /** 构造委托。 */
    public BattlePhaseHeartbeatDelegate(BattleHeartbeatTickSystem system) {
        this.system = system;
    }

    @Override
    public void accept(long nowMillis) {
        system.tick(nowMillis);
    }
}
