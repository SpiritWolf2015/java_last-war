package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;

/** HeartbeatTickDelegate：把心跳 tick 委托给 BattleHeartbeatTickSystem。 */
public class HeartbeatTickDelegate implements LongConsumer {

    private final BattleHeartbeatTickSystem system;

    public HeartbeatTickDelegate(BattleHeartbeatTickSystem system) {
        this.system = system;
    }

    @Override
    public void accept(long nowMillis) {
        system.tick(nowMillis);
    }
}
