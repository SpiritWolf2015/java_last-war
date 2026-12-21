package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 技能类型的查找服务。
 *
 * <p>{@link SkillType} 是纯数据载体，其编码查找按贫血化判据落在服务层。
 */
public class SkillTypeService implements InBattleService {
    /**
     * 根据编码获取技能类型，未找到返回 {@link SkillType#UNKNOWN}。
     *
     * @param code 技能类型编码
     * @return 对应的技能类型
     */
    /**
     * 按编码查找技能类型的静态纯函数，供值对象等无需本场 service 实例的调用方复用。
     *
     * @param code 技能类型编码
     * @return 对应的技能类型，未找到返回 {@link SkillType#UNKNOWN}
     */
    public static SkillType typeOf(int code) {
        for (SkillType type : SkillType.values()) {
            if (type.getCode() == code) {
                return type;
            }
        }
        return SkillType.UNKNOWN;
    }

    public SkillType fromCode(int code) {
        return typeOf(code);
    }
}
