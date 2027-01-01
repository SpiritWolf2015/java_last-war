package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

/**
 * 被动技能触发类型的查找服务。
 *
 * <p>{@link PassiveSkillTriggerType} 是纯数据枚举，其查找逻辑按贫血化判据落在服务层。
 */
public final class PassiveSkillTriggerTypeService implements InBattleService {

    /** 由编译期图构造，承接枚举查找与协议转换。 */
    @Inject
    public PassiveSkillTriggerTypeService() {
    }
    /**
     * 根据编码获取触发类型。
     *
     * @param code 触发类型编码
     * @return 对应的枚举，未找到返回 {@link PassiveSkillTriggerType#NONE}
     */
    public PassiveSkillTriggerType fromCode(int code) {
        for (PassiveSkillTriggerType t : PassiveSkillTriggerType.values()) {
            if (t.getCode() == code) {
                return t;
            }
        }
        return PassiveSkillTriggerType.NONE;
    }
}
