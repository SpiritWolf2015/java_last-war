package com.gzc.just.play.last.war.sceneserver.attribute;

/** ModifierType（自 AttributeModifier 拆分出的顶层类型）。 */
public enum ModifierType {
    /** 固定值加成 */
    FIXED_VALUE,
    /** 百分比加成 */
    PERCENT,
    /** 两者都有 */
    MIXED;
}
