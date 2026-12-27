package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;

/**
 * GameObject 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class GameObjectWriteDao implements InBattleDao {

    @Inject
    public GameObjectWriteDao() {
    }

    /** setPosX 的具名更新入口。 */
    public static void setPosX(GameObject pojo, double value) {
        pojo.setPosX(value);
    }

    /** setPosY 的具名更新入口。 */
    public static void setPosY(GameObject pojo, double value) {
        pojo.setPosY(value);
    }

    /** setPosZ 的具名更新入口。 */
    public static void setPosZ(GameObject pojo, double value) {
        pojo.setPosZ(value);
    }

    /** setDirectionX 的具名更新入口。 */
    public static void setDirectionX(GameObject pojo, float value) {
        pojo.setDirectionX(value);
    }

    /** setDirectionY 的具名更新入口。 */
    public static void setDirectionY(GameObject pojo, float value) {
        pojo.setDirectionY(value);
    }

    /** setDirectionZ 的具名更新入口。 */
    public static void setDirectionZ(GameObject pojo, float value) {
        pojo.setDirectionZ(value);
    }

}
