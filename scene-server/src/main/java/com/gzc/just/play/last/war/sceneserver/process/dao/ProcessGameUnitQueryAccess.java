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

    int getArmorPenetration(GameUnit pojo);

    int getArmorPenetrationPercentPermille(GameUnit pojo);

    double getAttack(GameUnit pojo);

    int getAttackDist(GameUnit pojo);

    int getAttackSpeed(GameUnit pojo);

    BattleCapabilityBundle getBattleSession(GameUnit pojo);

    GameObjectCamp getCamp(GameUnit pojo);

    int getCritDamage(GameUnit pojo);

    int getCritRate(GameUnit pojo);

    double getCriticalRate(GameUnit pojo);

    long getCurrentEnemyObjGuid(GameUnit pojo);

    int getCurrentHealth(GameUnit pojo);

    int getCurrentMana(GameUnit pojo);

    int getDamageReduceRate(GameUnit pojo);

    int getDeathCount(GameUnit pojo);

    double getDefense(GameUnit pojo);

    int getDodgeRate(GameUnit pojo);

    double getHealthRecoverAccumulator(GameUnit pojo);

    long getHealthRecoverDelay(GameUnit pojo);

    double getHealthRecoverRate(GameUnit pojo);

    int[] getHurtAmounts(GameUnit pojo);

    long[] getHurtAttackerObjGuids(GameUnit pojo);

    int getHurtRecordPos(GameUnit pojo);

    int[] getHurtSourceTypes(GameUnit pojo);

    long[] getHurtTimesMillis(GameUnit pojo);

    int getKillCount(GameUnit pojo);

    long getLastDamageTakenTimeMillis(GameUnit pojo);

    long getLastManaConsumeTimeMillis(GameUnit pojo);

    float getLifeSteal(GameUnit pojo);

    List<GameUnitListener> getListeners(GameUnit pojo);

    int getMagicAttack(GameUnit pojo);

    int getMagicDamageReduceNum(GameUnit pojo);

    int getMagicDamageReduceRate(GameUnit pojo);

    int getMagicDefense(GameUnit pojo);

    int getMagicPenetration(GameUnit pojo);

    int getMagicPenetrationPercentPermille(GameUnit pojo);

    double getManaRecoverAccumulator(GameUnit pojo);

    long getManaRecoverDelay(GameUnit pojo);

    double getManaRecoverRate(GameUnit pojo);

    long getMasterGuid(GameUnit pojo);

    int getMaxHealth(GameUnit pojo);

    int getMaxMana(GameUnit pojo);

    long getObjectId(GameUnit pojo);

    GameObjectType getObjectType(GameUnit pojo);

    int getPersonalCp(GameUnit pojo);

    int getPhysicalAttack(GameUnit pojo);

    int getPhysicalDamageReduceNum(GameUnit pojo);

    int getPhysicalDamageReduceRate(GameUnit pojo);

    int getPhysicalDefense(GameUnit pojo);

    double getPosX(GameUnit pojo);

    double getPosY(GameUnit pojo);

    double getPosZ(GameUnit pojo);

    long getShieldExpireTimeMillis(GameUnit pojo);

    int getShieldValue(GameUnit pojo);

    float getSpellVamp(GameUnit pojo);

    int getTeamCp(GameUnit pojo);

    int getTotalDamageReceived(GameUnit pojo);

    int getTrueDamageReduceNum(GameUnit pojo);

    int getTrueDamageReduceRate(GameUnit pojo);

    boolean isDead(GameUnit pojo);

    boolean isStunned(GameUnit pojo);

    void setActive(GameUnit pojo, boolean arg0);

    void setLastUpdateTime(GameUnit pojo, long arg0);

    void setPosX(GameUnit pojo, double arg0);

    void setPosY(GameUnit pojo, double arg0);

    void setPosZ(GameUnit pojo, double arg0);

    long getBlindEndTime(GameUnit pojo);

    long getDisarmEndTime(GameUnit pojo);

    long getRootEndTime(GameUnit pojo);

    long getSilenceEndTime(GameUnit pojo);

    long getStunEndTime(GameUnit pojo);

    /** isBlinded 的具名入口。 */
    boolean isBlinded(GameUnit pojo);

    /** isDisarmed 的具名入口。 */
    boolean isDisarmed(GameUnit pojo);

    /** isRooted 的具名入口。 */
    boolean isRooted(GameUnit pojo);

    /** isSilenced 的具名入口。 */
    boolean isSilenced(GameUnit pojo);
}
