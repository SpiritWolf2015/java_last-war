package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** PendingHit（自 FlyEffect 拆分出的顶层类型）。 */
public final class PendingHit {
    final GameUnit target;

    PendingHit(GameUnit target) {
        this.target = target;
    }
}
