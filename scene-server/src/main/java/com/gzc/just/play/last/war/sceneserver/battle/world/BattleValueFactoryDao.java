package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * 战斗内值对象构造入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class BattleValueFactoryDao implements InBattleDao {

    @Inject
    public BattleValueFactoryDao() {
    }

    /** 构造 Position 值对象。 */
    public static Position position(double x, double y, double z) {
        return new Position(x, y, z);
    }

    /** 构造 Vector3 值对象。 */
    public static Vector3 vector3(double x, double y, double z) {
        return new Vector3(x, y, z);
    }

    /** 构造 WorldPoint 值对象。 */
    public static WorldPoint worldPoint(double x, double z) {
        return new WorldPoint(x, z);
    }

    /** 构造 UnitMovementState 值对象。 */
    public static UnitMovementState unitMovementState() {
        return new UnitMovementState();
    }

    /** 构造 MoveDirResult 值对象。 */
    public static MoveDirResult moveDirResult() {
        return new MoveDirResult();
    }

    /** 构造 AttributeValue 值对象。 */
    public static AttributeValue attributeValue(AttributeType type, double baseValue) {
        return new AttributeValue(type, baseValue);
    }

    /** 构造 BattlePlayer 值对象。 */
    public static BattlePlayer battlePlayer(long playerId, String playerName) {
        return new BattlePlayer(playerId, playerName);
    }

}
