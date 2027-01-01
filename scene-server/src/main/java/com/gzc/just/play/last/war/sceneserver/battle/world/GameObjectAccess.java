package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 场景对象坐标与方向的只读窄接口：由本场 GameObjectService 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 service 实现类型。
 */
public interface GameObjectAccess {

    Position getPosition(GameObject obj);

    void setPosition(GameObject obj, Position position);

    Vector3 getDirection(GameObject obj);

    void setDirection(GameObject obj, Vector3 direction);

    double getDistance(GameObject self, GameObject other);

    String getDebugString(GameObject obj);

    String toDebugString(GameObject obj);

    boolean isAlive(GameObject obj);

}
