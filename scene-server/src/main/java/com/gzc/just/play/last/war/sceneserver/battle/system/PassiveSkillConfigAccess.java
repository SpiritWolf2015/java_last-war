package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动技能配置约束能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface PassiveSkillConfigAccess {

    /** 触发条件列表的只读视图。 */
    List<PassiveSkillTriggerType> getTriggerTypes(PassiveSkillConfig cfg);

    /** 被动效果列表的只读视图。 */
    List<PassiveEffectConfig> getPassiveEffects(PassiveSkillConfig cfg);

    /** 追加触发条件。 */
    void addTriggerType(PassiveSkillConfig cfg, PassiveSkillTriggerType type);

    /** 设置冷却时间，下限为 0。 */
    void setCooldownMs(PassiveSkillConfig cfg, int value);

    /** 设置触发概率，截断到 0~1000。 */
    void setTriggerRatePermille(PassiveSkillConfig cfg, int value);

    /** 设置触发频率，下限为 1。 */
    void setTriggerInterval(PassiveSkillConfig cfg, int value);

    /** 设置目标类型。 */
    void setTargetType(PassiveSkillConfig cfg, PassiveSkillTargetType type);

    /** 设置消耗 CP，下限为 0。 */
    void setConsumeCp(PassiveSkillConfig cfg, int value);

    /** 设置消耗 HP，下限为 0。 */
    void setConsumeHp(PassiveSkillConfig cfg, int value);

    /** 设置消耗 MP，下限为 0。 */
    void setConsumeMp(PassiveSkillConfig cfg, int value);

    /** 设置被动效果列表。 */
    void setPassiveEffects(PassiveSkillConfig cfg, List<PassiveEffectConfig> effects);

    /** 追加被动效果。 */
    void addPassiveEffect(PassiveSkillConfig cfg, PassiveEffectConfig effectCfg);

    /** 设置起始后续效果编号列表。 */
    void setStartNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids);

    /** 设置结束后续效果编号列表。 */
    void setEndNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids);

    /** 设置触发后续效果编号列表。 */
    void setTriggerNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids);

    /** getPassiveSkillId 的具名入口。 */
    int getPassiveSkillId(PassiveSkillConfig pojo);

    /** setAffectBuilding 的具名入口。 */
    void setAffectBuilding(PassiveSkillConfig pojo, boolean arg0);

    /** setAffectHero 的具名入口。 */
    void setAffectHero(PassiveSkillConfig pojo, boolean arg0);

    /** setAffectMonster 的具名入口。 */
    void setAffectMonster(PassiveSkillConfig pojo, boolean arg0);

    /** setEffectWhenDead 的具名入口。 */
    void setEffectWhenDead(PassiveSkillConfig pojo, boolean arg0);

    /** setHasReleaseEffect 的具名入口。 */
    void setHasReleaseEffect(PassiveSkillConfig pojo, boolean arg0);

    /** setHasStartEffect 的具名入口。 */
    void setHasStartEffect(PassiveSkillConfig pojo, boolean arg0);

    /** setPassiveSkillId 的具名入口。 */
    void setPassiveSkillId(PassiveSkillConfig pojo, int arg0);

    /** setRangeType 的具名入口。 */
    void setRangeType(PassiveSkillConfig pojo, int arg0);

    /** setSendCooldown 的具名入口。 */
    void setSendCooldown(PassiveSkillConfig pojo, boolean arg0);
}
