package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.damage.CombatResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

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

    /** 构造 AStarPathResult 值对象。 */
    public static AStarPathResult aStarPathResult(boolean success, List<Cell> path, int expandedNodes) {
        return new AStarPathResult(success, path, expandedNodes);
    }

    /** 构造 DamageResult 值对象。 */
    public static DamageResult damageResult() {
        return new DamageResult();
    }

    /** 构造 DamageResult 值对象。 */
    public static DamageResult damageResult(GameUnit attacker, GameUnit target, int skillId, int baseDamage) {
        return new DamageResult(attacker, target, skillId, baseDamage);
    }

    /** 构造 DamageResult 值对象。 */
    public static DamageResult damageResult(long attackerId, long defenderId, int finalDamage, DamageType damageType) {
        return new DamageResult(attackerId, defenderId, finalDamage, damageType);
    }

    /** 构造 DamageResult 值对象。 */
    public static DamageResult damageResult(long attackerId, long defenderId, int damageAfterBonus,
        int damageAfterDefense, int finalDamage, int shieldAbsorb, DamageType damageType, boolean isCritical,
        float criticalMultiplier, boolean isDodged, boolean isLethal, boolean isResisted, long occurTime,
        String damageReason) {
        return new DamageResult(attackerId, defenderId, damageAfterBonus, damageAfterDefense, finalDamage, shieldAbsorb,
            damageType, isCritical, criticalMultiplier, isDodged, isLethal, isResisted, occurTime, damageReason);
    }

    /** 构造 CombatResult 值对象。 */
    public static CombatResult combatResult(DamageResult damageResult, int lifeSteal, boolean targetKilled) {
        return new CombatResult(damageResult, lifeSteal, targetKilled);
    }

    /** 构造 EnterBattleResult 值对象。 */
    public static EnterBattleResult enterBattleResult() {
        return new EnterBattleResult();
    }

    /** 构造 BattleUserInfo 值对象。 */
    public static BattleUserInfo battleUserInfo() {
        return new BattleUserInfo();
    }

    /** 构造 BattleUserInfo 值对象。 */
    public static BattleUserInfo battleUserInfo(long userId, long heroId, String userName) {
        return new BattleUserInfo(userId, heroId, userName);
    }

    /** 构造 Hero 值对象。 */
    public static Hero hero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
        GameObjectCamp camp, int maxHealth, int maxMana) {
        return new Hero(objectId, userId, heroTypeId, heroName, nickname, camp, maxHealth, maxMana);
    }

    /** 构造 HeroAiState 值对象。 */
    public static HeroAiState heroAiState(Hero owner) {
        return new HeroAiState(owner);
    }

    /** 构造 PassiveSkillConfig 值对象。 */
    public static PassiveSkillConfig passiveSkillConfig() {
        return new PassiveSkillConfig();
    }

    /** 构造 PassiveEffectConfig 值对象。 */
    public static PassiveEffectConfig passiveEffectConfig() {
        return new PassiveEffectConfig();
    }
    /** 构造 Hero 值对象（本场能力集合经窄接口传入）。 */
    public static Hero hero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
        GameObjectCamp camp, int maxHealth, int maxMana, BattleCombatAccess battleSession) {
        return new Hero(objectId, userId, heroTypeId, heroName, nickname, camp, maxHealth, maxMana,
            (BattleCapabilityBundle) battleSession);
    }
}
