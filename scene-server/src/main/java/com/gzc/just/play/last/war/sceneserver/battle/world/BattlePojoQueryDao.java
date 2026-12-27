package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 返回同族 pojo 的具名查询入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class BattlePojoQueryDao implements InBattleDao {

    @Inject
    public BattlePojoQueryDao() {
    }

    /** 查询单位移动状态。 */
    public static UnitMovementState getMovement(GameUnit pojo) {
        return pojo.getMovement();
    }

    /** 查询英雄 AI 状态。 */
    public static HeroAiState getHeroAi(Hero pojo) {
        return pojo.getHeroAi();
    }

    /** 查询 NPC 野怪出生点。 */
    public static Position getWmBornPos(NPC pojo) {
        return pojo.getWmBornPos();
    }

}
