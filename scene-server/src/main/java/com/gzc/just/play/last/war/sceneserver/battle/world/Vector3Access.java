package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 向量运算的只读窄接口：由本场战斗的 Vector3Service 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 service 实现类型。
 */
public interface Vector3Access {

    Vector3 scale(Vector3 self, float scalar);

    void normalize(Vector3 self);
}
