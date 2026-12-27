package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * Hero 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class HeroWriteDao implements InBattleDao {

    @Inject
    public HeroWriteDao() {
    }

    /** setReliveTimeMillis 的具名更新入口。 */
    public static void setReliveTimeMillis(Hero pojo, long value) {
        pojo.setReliveTimeMillis(value);
    }

    /** setBornX 的具名更新入口。 */
    public static void setBornX(Hero pojo, double value) {
        pojo.setBornX(value);
    }

    /** setBornY 的具名更新入口。 */
    public static void setBornY(Hero pojo, double value) {
        pojo.setBornY(value);
    }

    /** setBornZ 的具名更新入口。 */
    public static void setBornZ(Hero pojo, double value) {
        pojo.setBornZ(value);
    }

    /** setBornAngle 的具名更新入口。 */
    public static void setBornAngle(Hero pojo, double value) {
        pojo.setBornAngle(value);
    }

    /** setBornPosInitialized 的具名更新入口。 */
    public static void setBornPosInitialized(Hero pojo, boolean value) {
        pojo.setBornPosInitialized(value);
    }

    /** setAbsorbMonsterTypeId1 的具名更新入口。 */
    public static void setAbsorbMonsterTypeId1(Hero pojo, int value) {
        pojo.setAbsorbMonsterTypeId1(value);
    }

    /** setAbsorbSkillId1 的具名更新入口。 */
    public static void setAbsorbSkillId1(Hero pojo, int value) {
        pojo.setAbsorbSkillId1(value);
    }

    /** setAbsorbMonsterTypeId2 的具名更新入口。 */
    public static void setAbsorbMonsterTypeId2(Hero pojo, int value) {
        pojo.setAbsorbMonsterTypeId2(value);
    }

    /** setAbsorbSkillId2 的具名更新入口。 */
    public static void setAbsorbSkillId2(Hero pojo, int value) {
        pojo.setAbsorbSkillId2(value);
    }

    /** setFuryRuntimeInitialized 的具名更新入口。 */
    public static void setFuryRuntimeInitialized(Hero pojo, boolean value) {
        pojo.setFuryRuntimeInitialized(value);
    }

    /** setFuryValue 的具名更新入口。 */
    public static void setFuryValue(Hero pojo, int value) {
        pojo.setFuryValue(value);
    }

    /** setFuryState 的具名更新入口。 */
    public static void setFuryState(Hero pojo, int value) {
        pojo.setFuryState(value);
    }

    /** setFuryRunStartTimeMillis 的具名更新入口。 */
    public static void setFuryRunStartTimeMillis(Hero pojo, long value) {
        pojo.setFuryRunStartTimeMillis(value);
    }

    /** setAssistCount 的具名更新入口。 */
    public static void setAssistCount(Hero pojo, int value) {
        pojo.setAssistCount(value);
    }

}
