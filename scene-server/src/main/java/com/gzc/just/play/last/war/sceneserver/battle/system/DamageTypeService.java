package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;

/**
 * 伤害类型的查找与判定服务。
 *
 * <p>{@link DamageType} 是纯数据枚举，其查找与谓词逻辑按贫血化判据落在服务层。
 * 无状态，故用静态纯判定方法，无需注入、不改动 DI 装配图。
 */
public class DamageTypeService implements InBattleService {
    /**
     * 根据编码获取伤害类型。
     *
     * @param code 伤害类型编码
     * @return 对应的枚举，未找到返回 {@link DamageType#UNKNOWN}
     */
    public DamageType fromCode(int code) {
        for (DamageType type : DamageType.values()) {
            if (type.getCode() == code) {
                return type;
            }
        }
        return DamageType.UNKNOWN;
    }

    /**
     * 判断伤害类型是否可以被防御。
     *
     * @param type 伤害类型
     * @return 物理 / 魔法 / 混合伤害返回 true
     */
    public boolean canBeDefended(DamageType type) {
        return type == DamageType.PHYSICAL || type == DamageType.MAGICAL || type == DamageType.MIXED;
    }

    /**
     * 判断伤害类型是否为持续伤害。
     *
     * @param type 伤害类型
     * @return 毒 / 灼烧 / 流血返回 true
     */
    public boolean isDOT(DamageType type) {
        return type == DamageType.POISON || type == DamageType.BURN || type == DamageType.BLEED;
    }
}
