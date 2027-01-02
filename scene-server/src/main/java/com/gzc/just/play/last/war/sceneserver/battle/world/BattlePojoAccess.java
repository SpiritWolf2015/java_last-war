package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 战斗内 pojo 只读查询的窄接口：由本场 BattlePojoQueryDao 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 dao 实现类型。
 */
public interface BattlePojoAccess {

    UnitMovementState getMovement(GameUnit pojo);

    HeroAiState getHeroAi(Hero pojo);

    Position getWmBornPos(NPC pojo);

    /** getX 的具名入口。 */
    double getX(Position pojo);

    /** getZ 的具名入口。 */
    double getZ(Position pojo);
}
