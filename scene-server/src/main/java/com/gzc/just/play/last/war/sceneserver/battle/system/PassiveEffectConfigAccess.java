package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动效果配置约束能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface PassiveEffectConfigAccess {

    /** 设置基础比例，截断到 0~1000。 */
    void setPercentPermille(PassiveEffectConfig cfg, int value);

    /** 设置目标最大生命比例，截断到 0~1000。 */
    void setTargetMaxHpPercentPermille(PassiveEffectConfig cfg, int value);

    /** 设置自身最大生命比例，截断到 0~1000。 */
    void setSelfMaxHpPercentPermille(PassiveEffectConfig cfg, int value);

    /** 设置等待时间，下限为 0。 */
    void setWaitMillis(PassiveEffectConfig cfg, int value);

    /** 设置回生 HP 基数，下限为 0。 */
    void setHpBase(PassiveEffectConfig cfg, int value);

    /** 设置回生 HP 比例，截断到 0~1000。 */
    void setHpPercentPermille(PassiveEffectConfig cfg, int value);

    /** 设置回生 MP 基数，下限为 0。 */
    void setMpBase(PassiveEffectConfig cfg, int value);

    /** 设置回生 MP 比例，截断到 0~1000。 */
    void setMpPercentPermille(PassiveEffectConfig cfg, int value);
}
