package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * Vector3 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class Vector3WriteDao implements InBattleDao {

    @Inject
    public Vector3WriteDao() {
    }

    /** setX 的具名更新入口。 */
    public static void setX(Vector3 pojo, double value) {
        pojo.setX(value);
    }

    /** setY 的具名更新入口。 */
    public static void setY(Vector3 pojo, double value) {
        pojo.setY(value);
    }

    /** setZ 的具名更新入口。 */
    public static void setZ(Vector3 pojo, double value) {
        pojo.setZ(value);
    }

}
