package com.gzc.just.play.last.war.sceneserver.attribute;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;

/**
 * 属性修改器
 */
public class AttributeModifierSpec {
    final EffectConfig.AttributeType sourceAttribute;

    final float coefficient;

    final float flatValue;

    final boolean percentage;

    public AttributeModifierSpec(EffectConfig.AttributeType sourceAttribute,
        float coefficient, float flatValue, boolean percentage) {
        this.sourceAttribute = sourceAttribute;
        this.coefficient = coefficient;
        this.flatValue = flatValue;
        this.percentage = percentage;
    }

    public AttributeModifierSpec(EffectConfig.AttributeType sourceAttribute, float coefficient) {
        this(sourceAttribute, coefficient, 0, false);
    }

    public AttributeModifierSpec(float flatValue) {
        this(null, 0, flatValue, false);
    }

    public AttributeModifierSpec(float coefficient, boolean percentage) {
        this(null, coefficient, 0, percentage);
    }

    // Getter 方法
    public EffectConfig.AttributeType getSourceAttribute() {
        return sourceAttribute;
    }

    public float getCoefficient() {
        return coefficient;
    }

    public float getFlatValue() {
        return flatValue;
    }

    public boolean isPercentage() {
        return percentage;
    }

    // 兼容方法
    public EffectConfig.AttributeType getAttributeType() {
        return sourceAttribute;
    }
}
