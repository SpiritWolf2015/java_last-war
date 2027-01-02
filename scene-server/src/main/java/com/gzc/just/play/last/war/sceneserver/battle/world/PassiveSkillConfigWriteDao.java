package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * PassiveSkillConfig 状态具名更新入口（dao 独占 pojo 所有权）。
 */
public final class PassiveSkillConfigWriteDao implements InBattleDao {

    @Inject
    public PassiveSkillConfigWriteDao() {
    }

    /** setCooldownMs 的具名更新入口。 */
    public void setCooldownMs(PassiveSkillConfig pojo, int value) {
        pojo.setCooldownMs(value);
    }

    /** setTriggerRatePermille 的具名更新入口。 */
    public void setTriggerRatePermille(PassiveSkillConfig pojo, int value) {
        pojo.setTriggerRatePermille(value);
    }

    /** setTriggerInterval 的具名更新入口。 */
    public void setTriggerInterval(PassiveSkillConfig pojo, int value) {
        pojo.setTriggerInterval(value);
    }

    /** setTargetType 的具名更新入口。 */
    public void setTargetType(PassiveSkillConfig pojo, PassiveSkillTargetType value) {
        pojo.setTargetType(value);
    }

    /** setConsumeCp 的具名更新入口。 */
    public void setConsumeCp(PassiveSkillConfig pojo, int value) {
        pojo.setConsumeCp(value);
    }

    /** setConsumeHp 的具名更新入口。 */
    public void setConsumeHp(PassiveSkillConfig pojo, int value) {
        pojo.setConsumeHp(value);
    }

    /** setConsumeMp 的具名更新入口。 */
    public void setConsumeMp(PassiveSkillConfig pojo, int value) {
        pojo.setConsumeMp(value);
    }

    /** setPassiveEffects 的具名更新入口。 */
    public void setPassiveEffects(PassiveSkillConfig pojo, List<PassiveEffectConfig> value) {
        pojo.setPassiveEffects(value);
    }

    /** setStartNextEffectIds 的具名更新入口。 */
    public void setStartNextEffectIds(PassiveSkillConfig pojo, List<Integer> value) {
        pojo.setStartNextEffectIds(value);
    }

    /** setEndNextEffectIds 的具名更新入口。 */
    public void setEndNextEffectIds(PassiveSkillConfig pojo, List<Integer> value) {
        pojo.setEndNextEffectIds(value);
    }

    /** setTriggerNextEffectIds 的具名更新入口。 */
    public void setTriggerNextEffectIds(PassiveSkillConfig pojo, List<Integer> value) {
        pojo.setTriggerNextEffectIds(value);
    }

    /** setSendCooldown 的具名入口。 */
    public void setSendCooldown(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setSendCooldown(arg0);
    }

    /** setRangeType 的具名入口。 */
    public void setRangeType(PassiveSkillConfig pojo, int arg0) {
        pojo.setRangeType(arg0);
    }

    /** setPassiveSkillId 的具名入口。 */
    public void setPassiveSkillId(PassiveSkillConfig pojo, int arg0) {
        pojo.setPassiveSkillId(arg0);
    }

    /** setHasStartEffect 的具名入口。 */
    public void setHasStartEffect(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setHasStartEffect(arg0);
    }

    /** setHasReleaseEffect 的具名入口。 */
    public void setHasReleaseEffect(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setHasReleaseEffect(arg0);
    }

    /** setEffectWhenDead 的具名入口。 */
    public void setEffectWhenDead(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setEffectWhenDead(arg0);
    }

    /** setAffectMonster 的具名入口。 */
    public void setAffectMonster(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setAffectMonster(arg0);
    }

    /** setAffectHero 的具名入口。 */
    public void setAffectHero(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setAffectHero(arg0);
    }

    /** setAffectBuilding 的具名入口。 */
    public void setAffectBuilding(PassiveSkillConfig pojo, boolean arg0) {
        pojo.setAffectBuilding(arg0);
    }
}
