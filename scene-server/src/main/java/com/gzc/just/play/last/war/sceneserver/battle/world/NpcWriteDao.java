package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class NpcWriteDao implements InBattleDao {

    @Inject
    public NpcWriteDao() {
    }

    /** setBelongAltar 的具名更新入口。 */
    public static void setBelongAltar(NPC pojo, int value) {
        pojo.setBelongAltar(value);
    }

    /** setObjectType 的具名更新入口。 */
    public static void setObjectType(NPC pojo, GameObjectType value) {
        pojo.setObjectType(value);
    }

    /** setBelongPoint 的具名更新入口。 */
    public static void setBelongPoint(NPC pojo, int value) {
        pojo.setBelongPoint(value);
    }

}
