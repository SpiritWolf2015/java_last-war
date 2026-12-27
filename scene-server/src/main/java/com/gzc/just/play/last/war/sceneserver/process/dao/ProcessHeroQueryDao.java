package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * Hero 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessHeroQueryDao implements ProcessDao {

    @Inject
    public ProcessHeroQueryDao() {
    }

    /** getAssistCount 的具名入口。 */
    public static int getAssistCount(Hero pojo) {
        return pojo.getAssistCount();
    }

    /** getAttack 的具名入口。 */
    public static double getAttack(Hero pojo) {
        return pojo.getAttack();
    }

    /** getBattleSession 的具名入口。 */
    public static BattleCapabilityBundle getBattleSession(Hero pojo) {
        return pojo.getBattleSession();
    }

    /** getBornX 的具名入口。 */
    public static double getBornX(Hero pojo) {
        return pojo.getBornX();
    }

    /** getBornZ 的具名入口。 */
    public static double getBornZ(Hero pojo) {
        return pojo.getBornZ();
    }

    /** getBuyRebornTimes 的具名入口。 */
    public static int getBuyRebornTimes(Hero pojo) {
        return pojo.getBuyRebornTimes();
    }

    /** getDeathTime 的具名入口。 */
    public static long getDeathTime(Hero pojo) {
        return pojo.getDeathTime();
    }

    /** getDefense 的具名入口。 */
    public static double getDefense(Hero pojo) {
        return pojo.getDefense();
    }

    /** getDiamondUsed 的具名入口。 */
    public static int getDiamondUsed(Hero pojo) {
        return pojo.getDiamondUsed();
    }

    /** getExperience 的具名入口。 */
    public static long getExperience(Hero pojo) {
        return pojo.getExperience();
    }

    /** getGold 的具名入口。 */
    public static int getGold(Hero pojo) {
        return pojo.getGold();
    }

    /** getGoldSpent 的具名入口。 */
    public static int getGoldSpent(Hero pojo) {
        return pojo.getGoldSpent();
    }

    /** getGoodsComposedFlags 的具名入口。 */
    public static boolean[] getGoodsComposedFlags(Hero pojo) {
        return pojo.getGoodsComposedFlags();
    }

    /** getGoodsCounts 的具名入口。 */
    public static int[] getGoodsCounts(Hero pojo) {
        return pojo.getGoodsCounts();
    }

    /** getGoodsSkillIds 的具名入口。 */
    public static int[] getGoodsSkillIds(Hero pojo) {
        return pojo.getGoodsSkillIds();
    }

    /** getGoodsSpecialFlags 的具名入口。 */
    public static int[] getGoodsSpecialFlags(Hero pojo) {
        return pojo.getGoodsSpecialFlags();
    }

    /** getGoodsStateBeginTimeMillis 的具名入口。 */
    public static long[] getGoodsStateBeginTimeMillis(Hero pojo) {
        return pojo.getGoodsStateBeginTimeMillis();
    }

    /** getGoodsStates 的具名入口。 */
    public static int[] getGoodsStates(Hero pojo) {
        return pojo.getGoodsStates();
    }

    /** getGoodsTypeIds 的具名入口。 */
    public static int[] getGoodsTypeIds(Hero pojo) {
        return pojo.getGoodsTypeIds();
    }

    /** getHeroName 的具名入口。 */
    public static String getHeroName(Hero pojo) {
        return pojo.getHeroName();
    }

    /** getHeroRebornTimes 的具名入口。 */
    public static int getHeroRebornTimes(Hero pojo) {
        return pojo.getHeroRebornTimes();
    }

    /** getHeroTypeId 的具名入口。 */
    public static int getHeroTypeId(Hero pojo) {
        return pojo.getHeroTypeId();
    }

    /** getKillNPC 的具名入口。 */
    public static long getKillNPC(Hero pojo) {
        return pojo.getKillNPC();
    }

    /** getKillStreak 的具名入口。 */
    public static int getKillStreak(Hero pojo) {
        return pojo.getKillStreak();
    }

    /** getLevel 的具名入口。 */
    public static int getLevel(Hero pojo) {
        return pojo.getLevel();
    }

    /** getMaxHealth 的具名入口。 */
    public static int getMaxHealth(Hero pojo) {
        return pojo.getMaxHealth();
    }

    /** getMaxMana 的具名入口。 */
    public static int getMaxMana(Hero pojo) {
        return pojo.getMaxMana();
    }

    /** getNextLevelExp 的具名入口。 */
    public static long getNextLevelExp(Hero pojo) {
        return pojo.getNextLevelExp();
    }

    /** getNickname 的具名入口。 */
    public static String getNickname(Hero pojo) {
        return pojo.getNickname();
    }

    /** getObjectId 的具名入口。 */
    public static long getObjectId(Hero pojo) {
        return pojo.getObjectId();
    }

    /** getPersonalCp 的具名入口。 */
    public static int getPersonalCp(Hero pojo) {
        return pojo.getPersonalCp();
    }

    /** getReliveTimeMillis 的具名入口。 */
    public static long getReliveTimeMillis(Hero pojo) {
        return pojo.getReliveTimeMillis();
    }

    /** getTeamCp 的具名入口。 */
    public static int getTeamCp(Hero pojo) {
        return pojo.getTeamCp();
    }

    /** getUserId 的具名入口。 */
    public static long getUserId(Hero pojo) {
        return pojo.getUserId();
    }

    /** setAssistCount 的具名入口。 */
    public static void setAssistCount(Hero pojo, int arg0) {
        pojo.setAssistCount(arg0);
    }

    /** setBattlePower 的具名入口。 */
    public static void setBattlePower(Hero pojo, double arg0) {
        pojo.setBattlePower(arg0);
    }

    /** setBuyRebornTimes 的具名入口。 */
    public static void setBuyRebornTimes(Hero pojo, int arg0) {
        pojo.setBuyRebornTimes(arg0);
    }

    /** setDiamondUsed 的具名入口。 */
    public static void setDiamondUsed(Hero pojo, int arg0) {
        pojo.setDiamondUsed(arg0);
    }

    /** setExperience 的具名入口。 */
    public static void setExperience(Hero pojo, long arg0) {
        pojo.setExperience(arg0);
    }

    /** setFuryRunStartTimeMillis 的具名入口。 */
    public static void setFuryRunStartTimeMillis(Hero pojo, long arg0) {
        pojo.setFuryRunStartTimeMillis(arg0);
    }

    /** setFuryRuntimeInitialized 的具名入口。 */
    public static void setFuryRuntimeInitialized(Hero pojo, boolean arg0) {
        pojo.setFuryRuntimeInitialized(arg0);
    }

    /** setFuryValue 的具名入口。 */
    public static void setFuryValue(Hero pojo, int arg0) {
        pojo.setFuryValue(arg0);
    }

    /** setGold 的具名入口。 */
    public static void setGold(Hero pojo, int arg0) {
        pojo.setGold(arg0);
    }

    /** setGoldSpent 的具名入口。 */
    public static void setGoldSpent(Hero pojo, int arg0) {
        pojo.setGoldSpent(arg0);
    }

    /** setHeroAi 的具名入口。 */
    public static void setHeroAi(Hero pojo, HeroAiState arg0) {
        pojo.setHeroAi(arg0);
    }

    /** setHeroChoosed 的具名入口。 */
    public static void setHeroChoosed(Hero pojo, boolean arg0) {
        pojo.setHeroChoosed(arg0);
    }

    /** setHeroRebornTimes 的具名入口。 */
    public static void setHeroRebornTimes(Hero pojo, int arg0) {
        pojo.setHeroRebornTimes(arg0);
    }

    /** setKillNPC 的具名入口。 */
    public static void setKillNPC(Hero pojo, long arg0) {
        pojo.setKillNPC(arg0);
    }

    /** setKillStreak 的具名入口。 */
    public static void setKillStreak(Hero pojo, int arg0) {
        pojo.setKillStreak(arg0);
    }

    /** setLevel 的具名入口。 */
    public static void setLevel(Hero pojo, int arg0) {
        pojo.setLevel(arg0);
    }

    /** setLoadComplete 的具名入口。 */
    public static void setLoadComplete(Hero pojo, boolean arg0) {
        pojo.setLoadComplete(arg0);
    }

    /** setMasterGuid 的具名入口。 */
    public static void setMasterGuid(Hero pojo, long arg0) {
        pojo.setMasterGuid(arg0);
    }

    /** setMaxKillStreak 的具名入口。 */
    public static void setMaxKillStreak(Hero pojo, int arg0) {
        pojo.setMaxKillStreak(arg0);
    }

    /** setNextLevelExp 的具名入口。 */
    public static void setNextLevelExp(Hero pojo, long arg0) {
        pojo.setNextLevelExp(arg0);
    }

    /** setPosX 的具名入口。 */
    public static void setPosX(Hero pojo, double arg0) {
        pojo.setPosX(arg0);
    }

    /** setPosY 的具名入口。 */
    public static void setPosY(Hero pojo, double arg0) {
        pojo.setPosY(arg0);
    }

    /** setPosZ 的具名入口。 */
    public static void setPosZ(Hero pojo, double arg0) {
        pojo.setPosZ(arg0);
    }

    /** getMaxKillStreak 的具名入口。 */
    public static int getMaxKillStreak(Hero pojo) {
        return pojo.getMaxKillStreak();
    }

    /** getFuryRunStartTimeMillis 的具名入口。 */
    public static long getFuryRunStartTimeMillis(Hero pojo) {
        return pojo.getFuryRunStartTimeMillis();
    }

    /** getCurrentHealth 的具名入口。 */
    public static int getCurrentHealth(Hero pojo) {
        return pojo.getCurrentHealth();
    }

    /** getReliveEndTimeMillis 的具名入口。 */
    public static long getReliveEndTimeMillis(Hero pojo) {
        return pojo.getReliveEndTimeMillis();
    }
}
