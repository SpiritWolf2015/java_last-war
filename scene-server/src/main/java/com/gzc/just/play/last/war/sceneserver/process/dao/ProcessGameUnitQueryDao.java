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
public class ProcessGameUnitQueryDao implements ProcessDao {

    @Inject
    public ProcessGameUnitQueryDao() {
    }

    /** getArmorPenetration 的具名入口。 */
    public static int getArmorPenetration(GameUnit pojo) {
        return pojo.getArmorPenetration();
    }

    /** getArmorPenetrationPercentPermille 的具名入口。 */
    public static int getArmorPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getArmorPenetrationPercentPermille();
    }

    /** getAttack 的具名入口。 */
    public static double getAttack(GameUnit pojo) {
        return pojo.getAttack();
    }

    /** getAttackDist 的具名入口。 */
    public static int getAttackDist(GameUnit pojo) {
        return pojo.getAttackDist();
    }

    /** getAttackSpeed 的具名入口。 */
    public static int getAttackSpeed(GameUnit pojo) {
        return pojo.getAttackSpeed();
    }

    /** getBattleSession 的具名入口。 */
    public static BattleCapabilityBundle getBattleSession(GameUnit pojo) {
        return pojo.getBattleSession();
    }

    /** getCamp 的具名入口。 */
    public static GameObjectCamp getCamp(GameUnit pojo) {
        return pojo.getCamp();
    }

    /** getCritDamage 的具名入口。 */
    public static int getCritDamage(GameUnit pojo) {
        return pojo.getCritDamage();
    }

    /** getCritRate 的具名入口。 */
    public static int getCritRate(GameUnit pojo) {
        return pojo.getCritRate();
    }

    /** getCriticalRate 的具名入口。 */
    public static double getCriticalRate(GameUnit pojo) {
        return pojo.getCriticalRate();
    }

    /** getCurrentEnemyObjGuid 的具名入口。 */
    public static long getCurrentEnemyObjGuid(GameUnit pojo) {
        return pojo.getCurrentEnemyObjGuid();
    }

    /** getCurrentHealth 的具名入口。 */
    public static int getCurrentHealth(GameUnit pojo) {
        return pojo.getCurrentHealth();
    }

    /** getCurrentMana 的具名入口。 */
    public static int getCurrentMana(GameUnit pojo) {
        return pojo.getCurrentMana();
    }

    /** getDamageReduceRate 的具名入口。 */
    public static int getDamageReduceRate(GameUnit pojo) {
        return pojo.getDamageReduceRate();
    }

    /** getDeathCount 的具名入口。 */
    public static int getDeathCount(GameUnit pojo) {
        return pojo.getDeathCount();
    }

    /** getDefense 的具名入口。 */
    public static double getDefense(GameUnit pojo) {
        return pojo.getDefense();
    }

    /** getDodgeRate 的具名入口。 */
    public static int getDodgeRate(GameUnit pojo) {
        return pojo.getDodgeRate();
    }

    /** getHealthRecoverAccumulator 的具名入口。 */
    public static double getHealthRecoverAccumulator(GameUnit pojo) {
        return pojo.getHealthRecoverAccumulator();
    }

    /** getHealthRecoverDelay 的具名入口。 */
    public static long getHealthRecoverDelay(GameUnit pojo) {
        return pojo.getHealthRecoverDelay();
    }

    /** getHealthRecoverRate 的具名入口。 */
    public static double getHealthRecoverRate(GameUnit pojo) {
        return pojo.getHealthRecoverRate();
    }

    /** getHurtAmounts 的具名入口。 */
    public static int[] getHurtAmounts(GameUnit pojo) {
        return pojo.getHurtAmounts();
    }

    /** getHurtAttackerObjGuids 的具名入口。 */
    public static long[] getHurtAttackerObjGuids(GameUnit pojo) {
        return pojo.getHurtAttackerObjGuids();
    }

    /** getHurtRecordPos 的具名入口。 */
    public static int getHurtRecordPos(GameUnit pojo) {
        return pojo.getHurtRecordPos();
    }

    /** getHurtSourceTypes 的具名入口。 */
    public static int[] getHurtSourceTypes(GameUnit pojo) {
        return pojo.getHurtSourceTypes();
    }

    /** getHurtTimesMillis 的具名入口。 */
    public static long[] getHurtTimesMillis(GameUnit pojo) {
        return pojo.getHurtTimesMillis();
    }

    /** getKillCount 的具名入口。 */
    public static int getKillCount(GameUnit pojo) {
        return pojo.getKillCount();
    }

    /** getLastDamageTakenTimeMillis 的具名入口。 */
    public static long getLastDamageTakenTimeMillis(GameUnit pojo) {
        return pojo.getLastDamageTakenTimeMillis();
    }

    /** getLastManaConsumeTimeMillis 的具名入口。 */
    public static long getLastManaConsumeTimeMillis(GameUnit pojo) {
        return pojo.getLastManaConsumeTimeMillis();
    }

    /** getLifeSteal 的具名入口。 */
    public static float getLifeSteal(GameUnit pojo) {
        return pojo.getLifeSteal();
    }

    /** getListeners 的具名入口。 */
    public static List<GameUnitListener> getListeners(GameUnit pojo) {
        return pojo.getListeners();
    }

    /** getMagicAttack 的具名入口。 */
    public static int getMagicAttack(GameUnit pojo) {
        return pojo.getMagicAttack();
    }

    /** getMagicDamageReduceNum 的具名入口。 */
    public static int getMagicDamageReduceNum(GameUnit pojo) {
        return pojo.getMagicDamageReduceNum();
    }

    /** getMagicDamageReduceRate 的具名入口。 */
    public static int getMagicDamageReduceRate(GameUnit pojo) {
        return pojo.getMagicDamageReduceRate();
    }

    /** getMagicDefense 的具名入口。 */
    public static int getMagicDefense(GameUnit pojo) {
        return pojo.getMagicDefense();
    }

    /** getMagicPenetration 的具名入口。 */
    public static int getMagicPenetration(GameUnit pojo) {
        return pojo.getMagicPenetration();
    }

    /** getMagicPenetrationPercentPermille 的具名入口。 */
    public static int getMagicPenetrationPercentPermille(GameUnit pojo) {
        return pojo.getMagicPenetrationPercentPermille();
    }

    /** getManaRecoverAccumulator 的具名入口。 */
    public static double getManaRecoverAccumulator(GameUnit pojo) {
        return pojo.getManaRecoverAccumulator();
    }

    /** getManaRecoverDelay 的具名入口。 */
    public static long getManaRecoverDelay(GameUnit pojo) {
        return pojo.getManaRecoverDelay();
    }

    /** getManaRecoverRate 的具名入口。 */
    public static double getManaRecoverRate(GameUnit pojo) {
        return pojo.getManaRecoverRate();
    }

    /** getMasterGuid 的具名入口。 */
    public static long getMasterGuid(GameUnit pojo) {
        return pojo.getMasterGuid();
    }

    /** getMaxHealth 的具名入口。 */
    public static int getMaxHealth(GameUnit pojo) {
        return pojo.getMaxHealth();
    }

    /** getMaxMana 的具名入口。 */
    public static int getMaxMana(GameUnit pojo) {
        return pojo.getMaxMana();
    }

    /** getObjectId 的具名入口。 */
    public static long getObjectId(GameUnit pojo) {
        return pojo.getObjectId();
    }

    /** getObjectType 的具名入口。 */
    public static GameObjectType getObjectType(GameUnit pojo) {
        return pojo.getObjectType();
    }

    /** getPersonalCp 的具名入口。 */
    public static int getPersonalCp(GameUnit pojo) {
        return pojo.getPersonalCp();
    }

    /** getPhysicalAttack 的具名入口。 */
    public static int getPhysicalAttack(GameUnit pojo) {
        return pojo.getPhysicalAttack();
    }

    /** getPhysicalDamageReduceNum 的具名入口。 */
    public static int getPhysicalDamageReduceNum(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceNum();
    }

    /** getPhysicalDamageReduceRate 的具名入口。 */
    public static int getPhysicalDamageReduceRate(GameUnit pojo) {
        return pojo.getPhysicalDamageReduceRate();
    }

    /** getPhysicalDefense 的具名入口。 */
    public static int getPhysicalDefense(GameUnit pojo) {
        return pojo.getPhysicalDefense();
    }

    /** getPosX 的具名入口。 */
    public static double getPosX(GameUnit pojo) {
        return pojo.getPosX();
    }

    /** getPosY 的具名入口。 */
    public static double getPosY(GameUnit pojo) {
        return pojo.getPosY();
    }

    /** getPosZ 的具名入口。 */
    public static double getPosZ(GameUnit pojo) {
        return pojo.getPosZ();
    }

    /** getShieldExpireTimeMillis 的具名入口。 */
    public static long getShieldExpireTimeMillis(GameUnit pojo) {
        return pojo.getShieldExpireTimeMillis();
    }

    /** getShieldValue 的具名入口。 */
    public static int getShieldValue(GameUnit pojo) {
        return pojo.getShieldValue();
    }

    /** getSpellVamp 的具名入口。 */
    public static float getSpellVamp(GameUnit pojo) {
        return pojo.getSpellVamp();
    }

    /** getTeamCp 的具名入口。 */
    public static int getTeamCp(GameUnit pojo) {
        return pojo.getTeamCp();
    }

    /** getTotalDamageReceived 的具名入口。 */
    public static int getTotalDamageReceived(GameUnit pojo) {
        return pojo.getTotalDamageReceived();
    }

    /** getTrueDamageReduceNum 的具名入口。 */
    public static int getTrueDamageReduceNum(GameUnit pojo) {
        return pojo.getTrueDamageReduceNum();
    }

    /** getTrueDamageReduceRate 的具名入口。 */
    public static int getTrueDamageReduceRate(GameUnit pojo) {
        return pojo.getTrueDamageReduceRate();
    }

    /** isDead 的具名入口。 */
    public static boolean isDead(GameUnit pojo) {
        return pojo.isDead();
    }

    /** isStunned 的具名入口。 */
    public static boolean isStunned(GameUnit pojo) {
        return pojo.isStunned();
    }

    /** setActive 的具名入口。 */
    public static void setActive(GameUnit pojo, boolean arg0) {
        pojo.setActive(arg0);
    }

    /** setLastUpdateTime 的具名入口。 */
    public static void setLastUpdateTime(GameUnit pojo, long arg0) {
        pojo.setLastUpdateTime(arg0);
    }

    /** setPosX 的具名入口。 */
    public static void setPosX(GameUnit pojo, double arg0) {
        pojo.setPosX(arg0);
    }

    /** setPosY 的具名入口。 */
    public static void setPosY(GameUnit pojo, double arg0) {
        pojo.setPosY(arg0);
    }

    /** setPosZ 的具名入口。 */
    public static void setPosZ(GameUnit pojo, double arg0) {
        pojo.setPosZ(arg0);
    }

    /** getBlindEndTime 的具名入口。 */
    public static long getBlindEndTime(GameUnit pojo) {
        return pojo.getBlindEndTime();
    }

    /** getDisarmEndTime 的具名入口。 */
    public static long getDisarmEndTime(GameUnit pojo) {
        return pojo.getDisarmEndTime();
    }

    /** getRootEndTime 的具名入口。 */
    public static long getRootEndTime(GameUnit pojo) {
        return pojo.getRootEndTime();
    }

    /** getSilenceEndTime 的具名入口。 */
    public static long getSilenceEndTime(GameUnit pojo) {
        return pojo.getSilenceEndTime();
    }

    /** getStunEndTime 的具名入口。 */
    public static long getStunEndTime(GameUnit pojo) {
        return pojo.getStunEndTime();
    }
}
