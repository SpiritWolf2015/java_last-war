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

    /** queryAssistCount 的具名入口。 */
    public int queryAssistCount(Hero pojo) {
        return pojo.getAssistCount();
    }

    /** queryAttack 的具名入口。 */
    public double queryAttack(Hero pojo) {
        return pojo.getAttack();
    }

    /** queryBattleSession 的具名入口。 */
    public BattleCapabilityBundle queryBattleSession(Hero pojo) {
        return pojo.getBattleSession();
    }

    /** queryBornX 的具名入口。 */
    public double queryBornX(Hero pojo) {
        return pojo.getBornX();
    }

    /** queryBornZ 的具名入口。 */
    public double queryBornZ(Hero pojo) {
        return pojo.getBornZ();
    }

    /** queryBuyRebornTimes 的具名入口。 */
    public int queryBuyRebornTimes(Hero pojo) {
        return pojo.getBuyRebornTimes();
    }

    /** queryDeathTime 的具名入口。 */
    public long queryDeathTime(Hero pojo) {
        return pojo.getDeathTime();
    }

    /** queryDefense 的具名入口。 */
    public double queryDefense(Hero pojo) {
        return pojo.getDefense();
    }

    /** queryDiamondUsed 的具名入口。 */
    public int queryDiamondUsed(Hero pojo) {
        return pojo.getDiamondUsed();
    }

    /** queryExperience 的具名入口。 */
    public long queryExperience(Hero pojo) {
        return pojo.getExperience();
    }

    /** queryGold 的具名入口。 */
    public int queryGold(Hero pojo) {
        return pojo.getGold();
    }

    /** queryGoldSpent 的具名入口。 */
    public int queryGoldSpent(Hero pojo) {
        return pojo.getGoldSpent();
    }

    /** queryGoodsComposedFlags 的具名入口。 */
    public boolean[] queryGoodsComposedFlags(Hero pojo) {
        return pojo.getGoodsComposedFlags();
    }

    /** queryGoodsCounts 的具名入口。 */
    public int[] queryGoodsCounts(Hero pojo) {
        return pojo.getGoodsCounts();
    }

    /** queryGoodsSkillIds 的具名入口。 */
    public int[] queryGoodsSkillIds(Hero pojo) {
        return pojo.getGoodsSkillIds();
    }

    /** queryGoodsSpecialFlags 的具名入口。 */
    public int[] queryGoodsSpecialFlags(Hero pojo) {
        return pojo.getGoodsSpecialFlags();
    }

    /** queryGoodsStateBeginTimeMillis 的具名入口。 */
    public long[] queryGoodsStateBeginTimeMillis(Hero pojo) {
        return pojo.getGoodsStateBeginTimeMillis();
    }

    /** queryGoodsStates 的具名入口。 */
    public int[] queryGoodsStates(Hero pojo) {
        return pojo.getGoodsStates();
    }

    /** queryGoodsTypeIds 的具名入口。 */
    public int[] queryGoodsTypeIds(Hero pojo) {
        return pojo.getGoodsTypeIds();
    }

    /** queryHeroName 的具名入口。 */
    public String queryHeroName(Hero pojo) {
        return pojo.getHeroName();
    }

    /** queryHeroRebornTimes 的具名入口。 */
    public int queryHeroRebornTimes(Hero pojo) {
        return pojo.getHeroRebornTimes();
    }

    /** queryHeroTypeId 的具名入口。 */
    public int queryHeroTypeId(Hero pojo) {
        return pojo.getHeroTypeId();
    }

    /** queryKillNPC 的具名入口。 */
    public long queryKillNPC(Hero pojo) {
        return pojo.getKillNPC();
    }

    /** queryKillStreak 的具名入口。 */
    public int queryKillStreak(Hero pojo) {
        return pojo.getKillStreak();
    }

    /** queryLevel 的具名入口。 */
    public int queryLevel(Hero pojo) {
        return pojo.getLevel();
    }

    /** queryMaxHealth 的具名入口。 */
    public int queryMaxHealth(Hero pojo) {
        return pojo.getMaxHealth();
    }

    /** queryMaxMana 的具名入口。 */
    public int queryMaxMana(Hero pojo) {
        return pojo.getMaxMana();
    }

    /** queryNextLevelExp 的具名入口。 */
    public long queryNextLevelExp(Hero pojo) {
        return pojo.getNextLevelExp();
    }

    /** queryNickname 的具名入口。 */
    public String queryNickname(Hero pojo) {
        return pojo.getNickname();
    }

    /** queryObjectId 的具名入口。 */
    public long queryObjectId(Hero pojo) {
        return pojo.getObjectId();
    }

    /** queryPersonalCp 的具名入口。 */
    public int queryPersonalCp(Hero pojo) {
        return pojo.getPersonalCp();
    }

    /** queryReliveTimeMillis 的具名入口。 */
    public long queryReliveTimeMillis(Hero pojo) {
        return pojo.getReliveTimeMillis();
    }

    /** queryTeamCp 的具名入口。 */
    public int queryTeamCp(Hero pojo) {
        return pojo.getTeamCp();
    }

    /** queryUserId 的具名入口。 */
    public long queryUserId(Hero pojo) {
        return pojo.getUserId();
    }

    /** updateAssistCount 的具名入口。 */
    public void updateAssistCount(Hero pojo, int arg0) {
        pojo.setAssistCount(arg0);
    }

    /** updateBattlePower 的具名入口。 */
    public void updateBattlePower(Hero pojo, double arg0) {
        pojo.setBattlePower(arg0);
    }

    /** updateBuyRebornTimes 的具名入口。 */
    public void updateBuyRebornTimes(Hero pojo, int arg0) {
        pojo.setBuyRebornTimes(arg0);
    }

    /** updateDiamondUsed 的具名入口。 */
    public void updateDiamondUsed(Hero pojo, int arg0) {
        pojo.setDiamondUsed(arg0);
    }

    /** updateExperience 的具名入口。 */
    public void updateExperience(Hero pojo, long arg0) {
        pojo.setExperience(arg0);
    }

    /** updateFuryRunStartTimeMillis 的具名入口。 */
    public void updateFuryRunStartTimeMillis(Hero pojo, long arg0) {
        pojo.setFuryRunStartTimeMillis(arg0);
    }

    /** updateFuryRuntimeInitialized 的具名入口。 */
    public void updateFuryRuntimeInitialized(Hero pojo, boolean arg0) {
        pojo.setFuryRuntimeInitialized(arg0);
    }

    /** updateFuryValue 的具名入口。 */
    public void updateFuryValue(Hero pojo, int arg0) {
        pojo.setFuryValue(arg0);
    }

    /** updateGold 的具名入口。 */
    public void updateGold(Hero pojo, int arg0) {
        pojo.setGold(arg0);
    }

    /** updateGoldSpent 的具名入口。 */
    public void updateGoldSpent(Hero pojo, int arg0) {
        pojo.setGoldSpent(arg0);
    }

    /** updateHeroAi 的具名入口。 */
    public void updateHeroAi(Hero pojo, HeroAiState arg0) {
        pojo.setHeroAi(arg0);
    }

    /** updateHeroChoosed 的具名入口。 */
    public void updateHeroChoosed(Hero pojo, boolean arg0) {
        pojo.setHeroChoosed(arg0);
    }

    /** updateHeroRebornTimes 的具名入口。 */
    public void updateHeroRebornTimes(Hero pojo, int arg0) {
        pojo.setHeroRebornTimes(arg0);
    }

    /** updateKillNPC 的具名入口。 */
    public void updateKillNPC(Hero pojo, long arg0) {
        pojo.setKillNPC(arg0);
    }

    /** updateKillStreak 的具名入口。 */
    public void updateKillStreak(Hero pojo, int arg0) {
        pojo.setKillStreak(arg0);
    }

    /** updateLevel 的具名入口。 */
    public void updateLevel(Hero pojo, int arg0) {
        pojo.setLevel(arg0);
    }

    /** updateLoadComplete 的具名入口。 */
    public void updateLoadComplete(Hero pojo, boolean arg0) {
        pojo.setLoadComplete(arg0);
    }

    /** updateMasterGuid 的具名入口。 */
    public void updateMasterGuid(Hero pojo, long arg0) {
        pojo.setMasterGuid(arg0);
    }

    /** updateMaxKillStreak 的具名入口。 */
    public void updateMaxKillStreak(Hero pojo, int arg0) {
        pojo.setMaxKillStreak(arg0);
    }

    /** updateNextLevelExp 的具名入口。 */
    public void updateNextLevelExp(Hero pojo, long arg0) {
        pojo.setNextLevelExp(arg0);
    }

    /** updatePosX 的具名入口。 */
    public void updatePosX(Hero pojo, double arg0) {
        pojo.setPosX(arg0);
    }

    /** updatePosY 的具名入口。 */
    public void updatePosY(Hero pojo, double arg0) {
        pojo.setPosY(arg0);
    }

    /** updatePosZ 的具名入口。 */
    public void updatePosZ(Hero pojo, double arg0) {
        pojo.setPosZ(arg0);
    }

    /** queryMaxKillStreak 的具名入口。 */
    public int queryMaxKillStreak(Hero pojo) {
        return pojo.getMaxKillStreak();
    }

    /** queryFuryRunStartTimeMillis 的具名入口。 */
    public long queryFuryRunStartTimeMillis(Hero pojo) {
        return pojo.getFuryRunStartTimeMillis();
    }

    /** queryCurrentHealth 的具名入口。 */
    public int queryCurrentHealth(Hero pojo) {
        return pojo.getCurrentHealth();
    }

    /** queryReliveEndTimeMillis 的具名入口。 */
    public long queryReliveEndTimeMillis(Hero pojo) {
        return pojo.getReliveEndTimeMillis();
    }

    /** queryDead 的具名入口。 */
    public boolean queryDead(Hero pojo) {
        return pojo.isDead();
    }

    /** queryOffline 的具名入口。 */
    public boolean queryOffline(Hero pojo) {
        return pojo.isOffline();
    }

    /** queryReliving 的具名入口。 */
    public boolean queryReliving(Hero pojo) {
        return pojo.isReliving();
    }
}
