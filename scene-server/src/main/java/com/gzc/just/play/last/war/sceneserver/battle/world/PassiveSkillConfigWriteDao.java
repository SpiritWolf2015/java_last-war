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

}
