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

    /** getArmorPenetration 的具名入口。 */
    public int getArmorPenetration(GameUnit pojo) {
        return pojo.getArmorPenetration();
    }

    /** getArmorPenetrationPercentPermille 的具名入口。 */
    public int getArmorPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getArmorPenetrationPercentPermille();
    }

    /** getAttack 的具名入口。 */
    public double getAttack(GameUnit pojo) {
        return pojo.getAttack();
    }

    /** getAttackDist 的具名入口。 */
    public int getAttackDist(GameUnit pojo) {
        return pojo.getAttackDist();
    }

    /** getAttackSpeed 的具名入口。 */
    public int getAttackSpeed(GameUnit pojo) {
        return pojo.getAttackSpeed();
    }

    /** getBattleSession 的具名入口。 */
    public BattleCapabilityBundle getBattleSession(GameUnit pojo) {
        return pojo.getBattleSession();
    }

    /** getCamp 的具名入口。 */
    public GameObjectCamp getCamp(GameUnit pojo) {
        return pojo.getCamp();
    }

    /** getCritDamage 的具名入口。 */
    public int getCritDamage(GameUnit pojo) {
        return pojo.getCritDamage();
    }

    /** getCritRate 的具名入口。 */
    public int getCritRate(GameUnit pojo) {
        return pojo.getCritRate();
    }

    /** getCriticalRate 的具名入口。 */
    public double getCriticalRate(GameUnit pojo) {
        return pojo.getCriticalRate();
    }

    /** getCurrentEnemyObjGuid 的具名入口。 */
    public long getCurrentEnemyObjGuid(GameUnit pojo) {
        return pojo.getCurrentEnemyObjGuid();
    }

    /** getCurrentHealth 的具名入口。 */
    public int getCurrentHealth(GameUnit pojo) {
        return pojo.getCurrentHealth();
    }

    /** getCurrentMana 的具名入口。 */
    public int getCurrentMana(GameUnit pojo) {
        return pojo.getCurrentMana();
    }

    /** getDamageReduceRate 的具名入口。 */
    public int getDamageReduceRate(GameUnit pojo) {
        return pojo.getDamageReduceRate();
    }

    /** getDeathCount 的具名入口。 */
    public int getDeathCount(GameUnit pojo) {
        return pojo.getDeathCount();
    }

    /** getDefense 的具名入口。 */
    public double getDefense(GameUnit pojo) {
        return pojo.getDefense();
    }

    /** getDodgeRate 的具名入口。 */
    public int getDodgeRate(GameUnit pojo) {
        return pojo.getDodgeRate();
    }

    /** getHealthRecoverAccumulator 的具名入口。 */
    public double getHealthRecoverAccumulator(GameUnit pojo) {
        return pojo.getHealthRecoverAccumulator();
    }

    /** getHealthRecoverDelay 的具名入口。 */
    public long getHealthRecoverDelay(GameUnit pojo) {
        return pojo.getHealthRecoverDelay();
    }

    /** getHealthRecoverRate 的具名入口。 */
    public double getHealthRecoverRate(GameUnit pojo) {
        return pojo.getHealthRecoverRate();
    }

    /** getHurtAmounts 的具名入口。 */
    public int[] getHurtAmounts(GameUnit pojo) {
        return pojo.getHurtAmounts();
    }

    /** getHurtAttackerObjGuids 的具名入口。 */
    public long[] getHurtAttackerObjGuids(GameUnit pojo) {
        return pojo.getHurtAttackerObjGuids();
    }

    /** getHurtRecordPos 的具名入口。 */
    public int getHurtRecordPos(GameUnit pojo) {
        return pojo.getHurtRecordPos();
    }

    /** getHurtSourceTypes 的具名入口。 */
    public int[] getHurtSourceTypes(GameUnit pojo) {
        return pojo.getHurtSourceTypes();
    }

    /** getHurtTimesMillis 的具名入口。 */
    public long[] getHurtTimesMillis(GameUnit pojo) {
        return pojo.getHurtTimesMillis();
    }

    /** getKillCount 的具名入口。 */
    public int getKillCount(GameUnit pojo) {
        return pojo.getKillCount();
    }

    /** getLastDamageTakenTimeMillis 的具名入口。 */
    public long getLastDamageTakenTimeMillis(GameUnit pojo) {
        return pojo.getLastDamageTakenTimeMillis();
    }

    /** getLastManaConsumeTimeMillis 的具名入口。 */
    public long getLastManaConsumeTimeMillis(GameUnit pojo) {
        return pojo.getLastManaConsumeTimeMillis();
    }

    /** getLifeSteal 的具名入口。 */
    public float getLifeSteal(GameUnit pojo) {
        return pojo.getLifeSteal();
    }

    /** getListeners 的具名入口。 */
    public List<GameUnitListener> getListeners(GameUnit pojo) {
        return pojo.getListeners();
    }

    /** getMagicAttack 的具名入口。 */
    public int getMagicAttack(GameUnit pojo) {
        return pojo.getMagicAttack();
    }

    /** getMagicDamageReduceNum 的具名入口。 */
    public int getMagicDamageReduceNum(GameUnit pojo) {
        return pojo.getMagicDamageReduceNum();
    }

    /** getMagicDamageReduceRate 的具名入口。 */
    public int getMagicDamageReduceRate(GameUnit pojo) {
        return pojo.getMagicDamageReduceRate();
    }

    /** getMagicDefense 的具名入口。 */
    public int getMagicDefense(GameUnit pojo) {
        return pojo.getMagicDefense();
    }

    /** getMagicPenetration 的具名入口。 */
    public int getMagicPenetration(GameUnit pojo) {
        return pojo.getMagicPenetration();
    }

    /** getMagicPenetrationPercentPermille 的具名入口。 */
    public int getMagicPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getMagicPenetrationPercentPermille();
    }

    /** getManaRecoverAccumulator 的具名入口。 */
    public double getManaRecoverAccumulator(GameUnit pojo) {
        return pojo.getManaRecoverAccumulator();
    }

    /** getManaRecoverDelay 的具名入口。 */
    public long getManaRecoverDelay(GameUnit pojo) {
        return pojo.getManaRecoverDelay();
    }

    /** getManaRecoverRate 的具名入口。 */
    public double getManaRecoverRate(GameUnit pojo) {
        return pojo.getManaRecoverRate();
    }

    /** getMasterGuid 的具名入口。 */
    public long getMasterGuid(GameUnit pojo) {
        return pojo.getMasterGuid();
    }

    /** getMaxHealth 的具名入口。 */
    public int getMaxHealth(GameUnit pojo) {
        return pojo.getMaxHealth();
    }

    /** getMaxMana 的具名入口。 */
    public int getMaxMana(GameUnit pojo) {
        return pojo.getMaxMana();
    }

    /** getObjectId 的具名入口。 */
    public long getObjectId(GameUnit pojo) {
        return pojo.getObjectId();
    }

    /** getObjectType 的具名入口。 */
    public GameObjectType getObjectType(GameUnit pojo) {
        return pojo.getObjectType();
    }

    /** getPersonalCp 的具名入口。 */
    public int getPersonalCp(GameUnit pojo) {
        return pojo.getPersonalCp();
    }

    /** getPhysicalAttack 的具名入口。 */
    public int getPhysicalAttack(GameUnit pojo) {
        return pojo.getPhysicalAttack();
    }

    /** getPhysicalDamageReduceNum 的具名入口。 */
    public int getPhysicalDamageReduceNum(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceNum();
    }

    /** getPhysicalDamageReduceRate 的具名入口。 */
    public int getPhysicalDamageReduceRate(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceRate();
    }

    /** getPhysicalDefense 的具名入口。 */
    public int getPhysicalDefense(GameUnit pojo) {
        return pojo.getPhysicalDefense();
    }

    /** getPosX 的具名入口。 */
    public double getPosX(GameUnit pojo) {
        return pojo.getPosX();
    }

    /** getPosY 的具名入口。 */
    public double getPosY(GameUnit pojo) {
        return pojo.getPosY();
    }

    /** getPosZ 的具名入口。 */
    public double getPosZ(GameUnit pojo) {
        return pojo.getPosZ();
    }

    /** getShieldExpireTimeMillis 的具名入口。 */
    public long getShieldExpireTimeMillis(GameUnit pojo) {
        return pojo.getShieldExpireTimeMillis();
    }

    /** getShieldValue 的具名入口。 */
    public int getShieldValue(GameUnit pojo) {
        return pojo.getShieldValue();
    }

    /** getSpellVamp 的具名入口。 */
    public float getSpellVamp(GameUnit pojo) {
        return pojo.getSpellVamp();
    }

    /** getTeamCp 的具名入口。 */
    public int getTeamCp(GameUnit pojo) {
        return pojo.getTeamCp();
    }

    /** getTotalDamageReceived 的具名入口。 */
    public int getTotalDamageReceived(GameUnit pojo) {
        return pojo.getTotalDamageReceived();
    }

    /** getTrueDamageReduceNum 的具名入口。 */
    public int getTrueDamageReduceNum(GameUnit pojo) {
        return pojo.getTrueDamageReduceNum();
    }

    /** getTrueDamageReduceRate 的具名入口。 */
    public int getTrueDamageReduceRate(GameUnit pojo) {
        return pojo.getTrueDamageReduceRate();
    }

    /** isDead 的具名入口。 */
    public boolean isDead(GameUnit pojo) {
        return pojo.isDead();
    }

    /** isStunned 的具名入口。 */
    public boolean isStunned(GameUnit pojo) {
        return pojo.isStunned();
    }

    /** setActive 的具名入口。 */
    public void setActive(GameUnit pojo, boolean arg0) {
        pojo.setActive(arg0);
    }

    /** setLastUpdateTime 的具名入口。 */
    public void setLastUpdateTime(GameUnit pojo, long arg0) {
        pojo.setLastUpdateTime(arg0);
    }

    /** setPosX 的具名入口。 */
    public void setPosX(GameUnit pojo, double arg0) {
        pojo.setPosX(arg0);
    }

    /** setPosY 的具名入口。 */
    public void setPosY(GameUnit pojo, double arg0) {
        pojo.setPosY(arg0);
    }

    /** setPosZ 的具名入口。 */
    public void setPosZ(GameUnit pojo, double arg0) {
        pojo.setPosZ(arg0);
    }

    /** getBlindEndTime 的具名入口。 */
    public long getBlindEndTime(GameUnit pojo) {
        return pojo.getBlindEndTime();
    }

    /** getDisarmEndTime 的具名入口。 */
    public long getDisarmEndTime(GameUnit pojo) {
        return pojo.getDisarmEndTime();
    }

    /** getRootEndTime 的具名入口。 */
    public long getRootEndTime(GameUnit pojo) {
        return pojo.getRootEndTime();
    }

    /** getSilenceEndTime 的具名入口。 */
    public long getSilenceEndTime(GameUnit pojo) {
        return pojo.getSilenceEndTime();
    }

    /** getStunEndTime 的具名入口。 */
    public long getStunEndTime(GameUnit pojo) {
        return pojo.getStunEndTime();
    }

    /** isBlinded 的具名入口。 */
    public boolean isBlinded(GameUnit pojo) {
        return pojo.isBlinded();
    }

    /** isDisarmed 的具名入口。 */
    public boolean isDisarmed(GameUnit pojo) {
        return pojo.isDisarmed();
    }

    /** isRooted 的具名入口。 */
    public boolean isRooted(GameUnit pojo) {
        return pojo.isRooted();
    }

    /** isSilenced 的具名入口。 */
    public boolean isSilenced(GameUnit pojo) {
        return pojo.isSilenced();
    }

    /** isAlive 的具名入口。 */
    public boolean isAlive(GameUnit pojo) {
        return pojo.isAlive();
    }

    /** isReliving 的具名入口。 */
    public boolean isReliving(GameUnit pojo) {
        return pojo.isReliving();
    }
}
