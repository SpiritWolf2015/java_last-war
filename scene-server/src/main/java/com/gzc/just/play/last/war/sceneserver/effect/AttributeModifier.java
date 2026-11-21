package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeType;

// 属性修改器
/** AttributeModifier（自 BuffEffect 拆分出的顶层类型）。 */
public class AttributeModifier {
    EffectAttributeType attributeType;

    float value;

    boolean isMultiplicative;

    AttributeModifier(EffectAttributeType attributeType, float value, boolean isMultiplicative) {
        this.attributeType = attributeType;
        this.value = value;
        this.isMultiplicative = isMultiplicative;
    }
}
