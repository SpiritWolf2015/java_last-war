package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 属性修改器
 */
public class EffectAttributeModifier {
    EffectAttributeType attributeType;

    float coefficient;

    boolean isMultiplicative;

    public EffectAttributeModifier(EffectAttributeType attributeType, float coefficient, boolean isMultiplicative) {
        this.attributeType = attributeType;
        this.coefficient = coefficient;
        this.isMultiplicative = isMultiplicative;
    }

    // Getter 方法
    public EffectAttributeType getAttributeType() {
        return attributeType;
    }

    public float getCoefficient() {
        return coefficient;
    }

    public boolean isMultiplicative() {
        return isMultiplicative;
    }

    // Setter 方法
    public void setAttributeType(EffectAttributeType attributeType) {
        this.attributeType = attributeType;
    }

    public void setCoefficient(float coefficient) {
        this.coefficient = coefficient;
    }

    public void setMultiplicative(boolean multiplicative) {
        isMultiplicative = multiplicative;
    }
}
