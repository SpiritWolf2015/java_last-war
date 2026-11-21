package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleCoordinator;

/**
 * actor 主循环 tick 委托，替代 processActorTick 方法引用，符合 JVM 热更一文件一主体规范。
 */
public class ActorTickDelegate implements LongConsumer {

    private final BattleLifecycleCoordinator lifecycleCoordinator;

    /** 构造委托。 */
    public ActorTickDelegate(BattleLifecycleCoordinator lifecycleCoordinator) {
        this.lifecycleCoordinator = lifecycleCoordinator;
    }

    @Override
    public void accept(long nowMillis) {
        lifecycleCoordinator.processActorTick(nowMillis);
    }
}
