package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.sight.cssight.EventSink;

/** SightEventSink：由 SightSystem 拆出的顶层 EventSink 实现。 */
public class SightEventSink implements EventSink {

    private final SightSystem owner;

    public SightEventSink(SightSystem owner) {
        this.owner = owner;
    }

    @Override
    public void onAppear(long watcherGuid, List<Long> objGuids) {
        owner.sendAppear(watcherGuid, objGuids, owner.currentUnits);
    }

    @Override
    public void onDisappear(long watcherGuid, List<Long> objGuids) {
        owner.sendDisappear(watcherGuid, objGuids, owner.currentUnits);
    }
}
