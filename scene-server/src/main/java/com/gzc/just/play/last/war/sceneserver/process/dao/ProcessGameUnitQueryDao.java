package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * GameUnit 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessGameUnitQueryDao implements ProcessDao, ProcessGameUnitQueryAccess {

    @Inject
    public ProcessGameUnitQueryDao() {
    }

    /** queryArmorPenetration 的具名入口。 */
    public int queryArmorPenetration(GameUnit pojo) {
        return pojo.getArmorPenetration();
    }

    /** queryArmorPenetrationPercentPermille 的具名入口。 */
    public int queryArmorPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getArmorPenetrationPercentPermille();
    }

    /** queryAttack 的具名入口。 */
    public double queryAttack(GameUnit pojo) {
        return pojo.getAttack();
    }

    /** queryAttackDist 的具名入口。 */
    public int queryAttackDist(GameUnit pojo) {
        return pojo.getAttackDist();
    }

    /** queryAttackSpeed 的具名入口。 */
    public int queryAttackSpeed(GameUnit pojo) {
        return pojo.getAttackSpeed();
    }

    /** queryBattleSession 的具名入口。 */
    public BattleCapabilityBundle queryBattleSession(GameUnit pojo) {
        return pojo.getBattleSession();
    }

    /** queryCamp 的具名入口。 */
    public GameObjectCamp queryCamp(GameUnit pojo) {
        return pojo.getCamp();
    }

    /** queryCritDamage 的具名入口。 */
    public int queryCritDamage(GameUnit pojo) {
        return pojo.getCritDamage();
    }

    /** queryCritRate 的具名入口。 */
    public int queryCritRate(GameUnit pojo) {
        return pojo.getCritRate();
    }

    /** queryCriticalRate 的具名入口。 */
    public double queryCriticalRate(GameUnit pojo) {
        return pojo.getCriticalRate();
    }

    /** queryCurrentEnemyObjGuid 的具名入口。 */
    public long queryCurrentEnemyObjGuid(GameUnit pojo) {
        return pojo.getCurrentEnemyObjGuid();
    }

    /** queryCurrentHealth 的具名入口。 */
    public int queryCurrentHealth(GameUnit pojo) {
        return pojo.getCurrentHealth();
    }

    /** queryCurrentMana 的具名入口。 */
    public int queryCurrentMana(GameUnit pojo) {
        return pojo.getCurrentMana();
    }

    /** queryDamageReduceRate 的具名入口。 */
    public int queryDamageReduceRate(GameUnit pojo) {
        return pojo.getDamageReduceRate();
    }

    /** queryDeathCount 的具名入口。 */
    public int queryDeathCount(GameUnit pojo) {
        return pojo.getDeathCount();
    }

    /** queryDefense 的具名入口。 */
    public double queryDefense(GameUnit pojo) {
        return pojo.getDefense();
    }

    /** queryDodgeRate 的具名入口。 */
    public int queryDodgeRate(GameUnit pojo) {
        return pojo.getDodgeRate();
    }

    /** queryHealthRecoverAccumulator 的具名入口。 */
    public double queryHealthRecoverAccumulator(GameUnit pojo) {
        return pojo.getHealthRecoverAccumulator();
    }

    /** queryHealthRecoverDelay 的具名入口。 */
    public long queryHealthRecoverDelay(GameUnit pojo) {
        return pojo.getHealthRecoverDelay();
    }

    /** queryHealthRecoverRate 的具名入口。 */
    public double queryHealthRecoverRate(GameUnit pojo) {
        return pojo.getHealthRecoverRate();
    }

    /** queryHurtAmounts 的具名入口。 */
    public int[] queryHurtAmounts(GameUnit pojo) {
        return pojo.getHurtAmounts();
    }

    /** queryHurtAttackerObjGuids 的具名入口。 */
    public long[] queryHurtAttackerObjGuids(GameUnit pojo) {
        return pojo.getHurtAttackerObjGuids();
    }

    /** queryHurtRecordPos 的具名入口。 */
    public int queryHurtRecordPos(GameUnit pojo) {
        return pojo.getHurtRecordPos();
    }

    /** queryHurtSourceTypes 的具名入口。 */
    public int[] queryHurtSourceTypes(GameUnit pojo) {
        return pojo.getHurtSourceTypes();
    }

    /** queryHurtTimesMillis 的具名入口。 */
    public long[] queryHurtTimesMillis(GameUnit pojo) {
        return pojo.getHurtTimesMillis();
    }

    /** queryKillCount 的具名入口。 */
    public int queryKillCount(GameUnit pojo) {
        return pojo.getKillCount();
    }

    /** queryLastDamageTakenTimeMillis 的具名入口。 */
    public long queryLastDamageTakenTimeMillis(GameUnit pojo) {
        return pojo.getLastDamageTakenTimeMillis();
    }

    /** queryLastManaConsumeTimeMillis 的具名入口。 */
    public long queryLastManaConsumeTimeMillis(GameUnit pojo) {
        return pojo.getLastManaConsumeTimeMillis();
    }

    /** queryLifeSteal 的具名入口。 */
    public float queryLifeSteal(GameUnit pojo) {
        return pojo.getLifeSteal();
    }

    /** queryListeners 的具名入口。 */
    public List<GameUnitListener> queryListeners(GameUnit pojo) {
        return pojo.getListeners();
    }

    /** queryMagicAttack 的具名入口。 */
    public int queryMagicAttack(GameUnit pojo) {
        return pojo.getMagicAttack();
    }

    /** queryMagicDamageReduceNum 的具名入口。 */
    public int queryMagicDamageReduceNum(GameUnit pojo) {
        return pojo.getMagicDamageReduceNum();
    }

    /** queryMagicDamageReduceRate 的具名入口。 */
    public int queryMagicDamageReduceRate(GameUnit pojo) {
        return pojo.getMagicDamageReduceRate();
    }

    /** queryMagicDefense 的具名入口。 */
    public int queryMagicDefense(GameUnit pojo) {
        return pojo.getMagicDefense();
    }

    /** queryMagicPenetration 的具名入口。 */
    public int queryMagicPenetration(GameUnit pojo) {
        return pojo.getMagicPenetration();
    }

    /** queryMagicPenetrationPercentPermille 的具名入口。 */
    public int queryMagicPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getMagicPenetrationPercentPermille();
    }

    /** queryManaRecoverAccumulator 的具名入口。 */
    public double queryManaRecoverAccumulator(GameUnit pojo) {
        return pojo.getManaRecoverAccumulator();
    }

    /** queryManaRecoverDelay 的具名入口。 */
    public long queryManaRecoverDelay(GameUnit pojo) {
        return pojo.getManaRecoverDelay();
    }

    /** queryManaRecoverRate 的具名入口。 */
    public double queryManaRecoverRate(GameUnit pojo) {
        return pojo.getManaRecoverRate();
    }

    /** queryMasterGuid 的具名入口。 */
    public long queryMasterGuid(GameUnit pojo) {
        return pojo.getMasterGuid();
    }

    /** queryMaxHealth 的具名入口。 */
    public int queryMaxHealth(GameUnit pojo) {
        return pojo.getMaxHealth();
    }

    /** queryMaxMana 的具名入口。 */
    public int queryMaxMana(GameUnit pojo) {
        return pojo.getMaxMana();
    }

    /** queryObjectId 的具名入口。 */
    public long queryObjectId(GameUnit pojo) {
        return pojo.getObjectId();
    }

    /** queryObjectType 的具名入口。 */
    public GameObjectType queryObjectType(GameUnit pojo) {
        return pojo.getObjectType();
    }

    /** queryPersonalCp 的具名入口。 */
    public int queryPersonalCp(GameUnit pojo) {
        return pojo.getPersonalCp();
    }

    /** queryPhysicalAttack 的具名入口。 */
    public int queryPhysicalAttack(GameUnit pojo) {
        return pojo.getPhysicalAttack();
    }

    /** queryPhysicalDamageReduceNum 的具名入口。 */
    public int queryPhysicalDamageReduceNum(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceNum();
    }

    /** queryPhysicalDamageReduceRate 的具名入口。 */
    public int queryPhysicalDamageReduceRate(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceRate();
    }

    /** queryPhysicalDefense 的具名入口。 */
    public int queryPhysicalDefense(GameUnit pojo) {
        return pojo.getPhysicalDefense();
    }

    /** queryPosX 的具名入口。 */
    public double queryPosX(GameUnit pojo) {
        return pojo.getPosX();
    }

    /** queryPosY 的具名入口。 */
    public double queryPosY(GameUnit pojo) {
        return pojo.getPosY();
    }

    /** queryPosZ 的具名入口。 */
    public double queryPosZ(GameUnit pojo) {
        return pojo.getPosZ();
    }

    /** queryShieldExpireTimeMillis 的具名入口。 */
    public long queryShieldExpireTimeMillis(GameUnit pojo) {
        return pojo.getShieldExpireTimeMillis();
    }

    /** queryShieldValue 的具名入口。 */
    public int queryShieldValue(GameUnit pojo) {
        return pojo.getShieldValue();
    }

    /** querySpellVamp 的具名入口。 */
    public float querySpellVamp(GameUnit pojo) {
        return pojo.getSpellVamp();
    }

    /** queryTeamCp 的具名入口。 */
    public int queryTeamCp(GameUnit pojo) {
        return pojo.getTeamCp();
    }

    /** queryTotalDamageReceived 的具名入口。 */
    public int queryTotalDamageReceived(GameUnit pojo) {
        return pojo.getTotalDamageReceived();
    }

    /** queryTrueDamageReduceNum 的具名入口。 */
    public int queryTrueDamageReduceNum(GameUnit pojo) {
        return pojo.getTrueDamageReduceNum();
    }

    /** queryTrueDamageReduceRate 的具名入口。 */
    public int queryTrueDamageReduceRate(GameUnit pojo) {
        return pojo.getTrueDamageReduceRate();
    }

    /** queryDead 的具名入口。 */
    public boolean queryDead(GameUnit pojo) {
        return pojo.isDead();
    }

    /** queryStunned 的具名入口。 */
    public boolean queryStunned(GameUnit pojo) {
        return pojo.isStunned();
    }

    /** updateActive 的具名入口。 */
    public void updateActive(GameUnit pojo, boolean arg0) {
        pojo.setActive(arg0);
    }

    /** updateLastUpdateTime 的具名入口。 */
    public void updateLastUpdateTime(GameUnit pojo, long arg0) {
        pojo.setLastUpdateTime(arg0);
    }

    /** updatePosX 的具名入口。 */
    public void updatePosX(GameUnit pojo, double arg0) {
        pojo.setPosX(arg0);
    }

    /** updatePosY 的具名入口。 */
    public void updatePosY(GameUnit pojo, double arg0) {
        pojo.setPosY(arg0);
    }

    /** updatePosZ 的具名入口。 */
    public void updatePosZ(GameUnit pojo, double arg0) {
        pojo.setPosZ(arg0);
    }

    /** queryBlindEndTime 的具名入口。 */
    public long queryBlindEndTime(GameUnit pojo) {
        return pojo.getBlindEndTime();
    }

    /** queryDisarmEndTime 的具名入口。 */
    public long queryDisarmEndTime(GameUnit pojo) {
        return pojo.getDisarmEndTime();
    }

    /** queryRootEndTime 的具名入口。 */
    public long queryRootEndTime(GameUnit pojo) {
        return pojo.getRootEndTime();
    }

    /** querySilenceEndTime 的具名入口。 */
    public long querySilenceEndTime(GameUnit pojo) {
        return pojo.getSilenceEndTime();
    }

    /** queryStunEndTime 的具名入口。 */
    public long queryStunEndTime(GameUnit pojo) {
        return pojo.getStunEndTime();
    }

    /** queryBlinded 的具名入口。 */
    public boolean queryBlinded(GameUnit pojo) {
        return pojo.isBlinded();
    }

    /** queryDisarmed 的具名入口。 */
    public boolean queryDisarmed(GameUnit pojo) {
        return pojo.isDisarmed();
    }

    /** queryRooted 的具名入口。 */
    public boolean queryRooted(GameUnit pojo) {
        return pojo.isRooted();
    }

    /** querySilenced 的具名入口。 */
    public boolean querySilenced(GameUnit pojo) {
        return pojo.isSilenced();
    }

    /** queryAlive 的具名入口。 */
    public boolean queryAlive(GameUnit pojo) {
        return pojo.isAlive();
    }

    /** queryReliving 的具名入口。 */
    public boolean queryReliving(GameUnit pojo) {
        return pojo.isReliving();
    }
}
