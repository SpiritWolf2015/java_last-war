package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/**
 * Position 具名查询入口（dao 独占 pojo 所有权），战斗作用域。
 */
@BattleScope
public final class PositionQueryDao implements InBattleDao {

    @Inject
    public PositionQueryDao() {
    }

    /** queryX 的具名入口。 */
    public double queryX(Position pojo) {
        return pojo.getX();
    }

    /** queryY 的具名入口。 */
    public double queryY(Position pojo) {
        return pojo.getY();
    }

    /** queryZ 的具名入口。 */
    public double queryZ(Position pojo) {
        return pojo.getZ();
    }
}
