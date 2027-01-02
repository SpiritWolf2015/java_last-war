package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.google.common.collect.ImmutableMap;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapSnapshot;

/**
 * 地图快照具名查询入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class NavMapSnapshotQueryDao implements InBattleDao {

    @Inject
    public NavMapSnapshotQueryDao() {
    }

    /** getByMapId 的具名入口。 */
    public ImmutableMap<Integer, GridNavMap> getByMapId(NavMapSnapshot pojo) {
        return pojo.getByMapId();
    }
}
