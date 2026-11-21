package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeType;

// 属性修改器集合
/** AttributeModifierSet（自 BuffEffect 拆分出的顶层类型）。 */
public class AttributeModifierSet {
    List<AttributeModifier> modifiers = new java.util.ArrayList<>();

    void addModifier(EffectAttributeType attributeType, float value, boolean isMultiplicative) {
        modifiers.add(new AttributeModifier(attributeType, value, isMultiplicative));
    }

    List<AttributeModifier> getModifiers() {
        return modifiers;
    }
}
