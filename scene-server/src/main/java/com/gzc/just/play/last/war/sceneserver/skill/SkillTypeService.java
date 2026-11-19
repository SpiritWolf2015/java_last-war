package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 技能类型的查找服务。
 *
 * <p>{@link SkillType} 是纯数据载体，其编码查找按贫血化判据落在服务层。
 */
public final class SkillTypeService implements InBattleService {

    private SkillTypeService() {
    }

    /**
     * 根据编码获取技能类型，未找到返回 {@link SkillType#UNKNOWN}。
     *
     * @param code 技能类型编码
     * @return 对应的技能类型
     */
    public static SkillType fromCode(int code) {
        for (SkillType type : SkillType.values()) {
            if (type.getCode() == code) {
                return type;
            }
        }
        return SkillType.UNKNOWN;
    }
}
