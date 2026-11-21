package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.function.LongSupplier;

/** NowMillisSupplier：提供 SightSystem 最近一次 tick 时间。 */
public class NowMillisSupplier implements LongSupplier {

    private final SightSystem owner;

    public NowMillisSupplier(SightSystem owner) {
        this.owner = owner;
    }

    @Override
    public long getAsLong() {
        return owner.lastTickNowMillis;
    }
}
