package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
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
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 战斗内值对象构造能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface BattleValueFactoryAccess {

    /** position 的具名构造入口。 */
    Position position(double x, double y, double z);

    /** vector3 的具名构造入口。 */
    Vector3 vector3(double x, double y, double z);

    /** unitMovementState 的具名构造入口。 */
    UnitMovementState unitMovementState();

    /** moveDirResult 的具名构造入口。 */
    MoveDirResult moveDirResult();

    /** attributeValue 的具名构造入口。 */
    AttributeValue attributeValue(AttributeType type, double baseValue);

    /** battlePlayer 的具名构造入口。 */
    BattlePlayer battlePlayer(long playerId, String playerName);

    /** damageResult 的具名构造入口。 */
    DamageResult damageResult();

    /** damageResult 的具名构造入口。 */
    DamageResult damageResult(GameUnit attacker, GameUnit target, int skillId, int baseDamage);

    /** damageResult 的具名构造入口。 */
    DamageResult damageResult(long attackerId, long defenderId, int finalDamage, DamageType damageType);

    /** damageResult 的具名构造入口。 */
    DamageResult damageResult(long attackerId, long defenderId, int damageAfterBonus, int damageAfterDefense,
        int finalDamage, int shieldAbsorb, DamageType damageType, boolean isCritical, float criticalMultiplier,
        boolean isDodged, boolean isLethal, boolean isResisted, long occurTime, String damageReason);

    /** combatResult 的具名构造入口。 */
    CombatResult combatResult(DamageResult damageResult, int lifeSteal, boolean targetKilled);

    /** enterBattleResult 的具名构造入口。 */
    EnterBattleResult enterBattleResult();

    /** battleUserInfo 的具名构造入口。 */
    BattleUserInfo battleUserInfo();

    /** battleUserInfo 的具名构造入口。 */
    BattleUserInfo battleUserInfo(long userId, long heroId, String userName);

    /** hero 的具名构造入口。 */
    Hero hero(long objectId, long userId, int heroTypeId, String heroName, String nickname, GameObjectCamp camp,
        int maxHealth, int maxMana);

    /** heroAiState 的具名构造入口。 */
    HeroAiState heroAiState(Hero owner);

    /** passiveSkillConfig 的具名构造入口。 */
    PassiveSkillConfig passiveSkillConfig();

    /** passiveEffectConfig 的具名构造入口。 */
    PassiveEffectConfig passiveEffectConfig();

    /** hero 的具名构造入口。 */
    Hero hero(long objectId, long userId, int heroTypeId, String heroName, String nickname, GameObjectCamp camp,
        int maxHealth, int maxMana, BattleCombatAccess battleSession);

    /** setBattleStateChange 的具名入口。 */
    void setBattleStateChange(EnterBattleResult pojo, GSToGC.BattleStateChange arg0);

    /** setErrorCode 的具名入口。 */
    void setErrorCode(EnterBattleResult pojo, int arg0);

    /** setHeroList 的具名入口。 */
    void setHeroList(EnterBattleResult pojo, GSToGC.HeroList arg0);

    /** setReconnect 的具名入口。 */
    void setReconnect(EnterBattleResult pojo, boolean arg0);

    /** setReconnectInfo 的具名入口。 */
    void setReconnectInfo(EnterBattleResult pojo, GSToGC.NotifyReconnectInfo arg0);

    /** setErrorCode 的具名入口。 */
    void setErrorCode(MoveDirResult pojo, int arg0);

    /** setNormalizedDirX 的具名入口。 */
    void setNormalizedDirX(MoveDirResult pojo, double arg0);

    /** setNormalizedDirZ 的具名入口。 */
    void setNormalizedDirZ(MoveDirResult pojo, double arg0);

    /** setSpeed 的具名入口。 */
    void setSpeed(MoveDirResult pojo, double arg0);
}
