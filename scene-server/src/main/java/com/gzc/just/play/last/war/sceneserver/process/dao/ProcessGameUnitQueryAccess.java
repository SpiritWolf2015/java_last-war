package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * GameUnit 运行态查询的只读窄接口：由 ProcessGameUnitQueryDao 承接，
 * 供跨契约族工厂持有，避免直接引用 ProcessDao 实现类型。
 */
public interface ProcessGameUnitQueryAccess {

    int queryArmorPenetration(GameUnit pojo);

    int queryArmorPenetrationPercentPermille(GameUnit pojo);

    double queryAttack(GameUnit pojo);

    int queryAttackDist(GameUnit pojo);

    int queryAttackSpeed(GameUnit pojo);

    BattleCapabilityBundle queryBattleSession(GameUnit pojo);

    GameObjectCamp queryCamp(GameUnit pojo);

    int queryCritDamage(GameUnit pojo);

    int queryCritRate(GameUnit pojo);

    double queryCriticalRate(GameUnit pojo);

    long queryCurrentEnemyObjGuid(GameUnit pojo);

    int queryCurrentHealth(GameUnit pojo);

    int queryCurrentMana(GameUnit pojo);

    int queryDamageReduceRate(GameUnit pojo);

    int queryDeathCount(GameUnit pojo);

    double queryDefense(GameUnit pojo);

    int queryDodgeRate(GameUnit pojo);

    double queryHealthRecoverAccumulator(GameUnit pojo);

    long queryHealthRecoverDelay(GameUnit pojo);

    double queryHealthRecoverRate(GameUnit pojo);

    int[] queryHurtAmounts(GameUnit pojo);

    long[] queryHurtAttackerObjGuids(GameUnit pojo);

    int queryHurtRecordPos(GameUnit pojo);

    int[] queryHurtSourceTypes(GameUnit pojo);

    long[] queryHurtTimesMillis(GameUnit pojo);

    int queryKillCount(GameUnit pojo);

    long queryLastDamageTakenTimeMillis(GameUnit pojo);

    long queryLastManaConsumeTimeMillis(GameUnit pojo);

    float queryLifeSteal(GameUnit pojo);

    List<GameUnitListener> queryListeners(GameUnit pojo);

    int queryMagicAttack(GameUnit pojo);

    int queryMagicDamageReduceNum(GameUnit pojo);

    int queryMagicDamageReduceRate(GameUnit pojo);

    int queryMagicDefense(GameUnit pojo);

    int queryMagicPenetration(GameUnit pojo);

    int queryMagicPenetrationPercentPermille(GameUnit pojo);

    double queryManaRecoverAccumulator(GameUnit pojo);

    long queryManaRecoverDelay(GameUnit pojo);

    double queryManaRecoverRate(GameUnit pojo);

    long queryMasterGuid(GameUnit pojo);

    int queryMaxHealth(GameUnit pojo);

    int queryMaxMana(GameUnit pojo);

    long queryObjectId(GameUnit pojo);

    GameObjectType queryObjectType(GameUnit pojo);

    int queryPersonalCp(GameUnit pojo);

    int queryPhysicalAttack(GameUnit pojo);

    int queryPhysicalDamageReduceNum(GameUnit pojo);

    int queryPhysicalDamageReduceRate(GameUnit pojo);

    int queryPhysicalDefense(GameUnit pojo);

    double queryPosX(GameUnit pojo);

    double queryPosY(GameUnit pojo);

    double queryPosZ(GameUnit pojo);

    long queryShieldExpireTimeMillis(GameUnit pojo);

    int queryShieldValue(GameUnit pojo);

    float querySpellVamp(GameUnit pojo);

    int queryTeamCp(GameUnit pojo);

    int queryTotalDamageReceived(GameUnit pojo);

    int queryTrueDamageReduceNum(GameUnit pojo);

    int queryTrueDamageReduceRate(GameUnit pojo);

    boolean queryDead(GameUnit pojo);

    boolean queryStunned(GameUnit pojo);

    void updateActive(GameUnit pojo, boolean arg0);

    void updateLastUpdateTime(GameUnit pojo, long arg0);

    void updatePosX(GameUnit pojo, double arg0);

    void updatePosY(GameUnit pojo, double arg0);

    void updatePosZ(GameUnit pojo, double arg0);

    long queryBlindEndTime(GameUnit pojo);

    long queryDisarmEndTime(GameUnit pojo);

    long queryRootEndTime(GameUnit pojo);

    long querySilenceEndTime(GameUnit pojo);

    long queryStunEndTime(GameUnit pojo);

    /** queryBlinded 的具名入口。 */
    boolean queryBlinded(GameUnit pojo);

    /** queryDisarmed 的具名入口。 */
    boolean queryDisarmed(GameUnit pojo);

    /** queryRooted 的具名入口。 */
    boolean queryRooted(GameUnit pojo);

    /** querySilenced 的具名入口。 */
    boolean querySilenced(GameUnit pojo);
}
