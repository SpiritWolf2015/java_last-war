package com.gzc.just.play.last.war.sceneserver.attribute;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 属性修改器 - 用于应用临时的属性修改
 *
 * 支持多种修改方式：
 * - 固定值加成/减少
 * - 百分比加成
 * - 临时修改
 * - 持续时间限制
 *
 * 对应C++的属性加成系统。状态判定见 {@link AttributeModifierService}。
 *
 * @author AI编程助手
 * @version 1.0
 * @since 2025-11-22
 */
@Getter
@Setter
public class AttributeModifier implements InBattlePojo {
    public enum ModifierType {
        /** 固定值加成 */
        FIXED_VALUE,
        /** 百分比加成 */
        PERCENT,
        /** 两者都有 */
        MIXED;
    }

    private final String id;

    private final String name;

    private final AttributeType attributeType;

    private final ModifierType modifierType;

    private final double value;

    private final double percentValue;

    private final long duration; // 持续时间（毫秒），-1表示永久

    private long startTime;

    private long endTime;

    private boolean active;

    /**
     * 创建属性修改器（固定值）
     *
     * @param id 修改器ID
     * @param name 修改器名称
     * @param attributeType 属性类型
     * @param value 固定值修改量
     * @param duration 持续时间（毫秒），-1表示永久
     * @param nowMillis 当前时间（毫秒），由调用方传入，pojo 不触达系统时间源
     */
    public AttributeModifier(String id, String name, AttributeType attributeType,
        double value, long duration, long nowMillis) {
        this.id = id;
        this.name = name;
        this.attributeType = attributeType;
        this.modifierType = ModifierType.FIXED_VALUE;
        this.value = value;
        this.percentValue = 0;
        this.duration = duration;
        this.active = true;
        this.startTime = nowMillis;
        this.endTime = duration < 0 ? Long.MAX_VALUE : startTime + duration;
    }

    /**
     * 创建属性修改器（百分比）
     *
     * @param id 修改器ID
     * @param name 修改器名称
     * @param attributeType 属性类型
     * @param percentValue 百分比值（0.1表示10%）
     * @param duration 持续时间（毫秒），-1表示永久
     * @param nowMillis 当前时间（毫秒），由调用方传入，pojo 不触达系统时间源
     */
    public AttributeModifier(String id, String name, AttributeType attributeType,
        double percentValue, long duration, boolean isPercent, long nowMillis) {
        this.id = id;
        this.name = name;
        this.attributeType = attributeType;
        this.modifierType = ModifierType.PERCENT;
        this.value = 0;
        this.percentValue = isPercent ? percentValue : 0;
        this.duration = duration;
        this.active = true;
        this.startTime = nowMillis;
        this.endTime = duration < 0 ? Long.MAX_VALUE : startTime + duration;
    }

    /**
     * 创建属性修改器（混合）
     *
     * @param id 修改器ID
     * @param name 修改器名称
     * @param attributeType 属性类型
     * @param value 固定值修改量
     * @param percentValue 百分比修改量
     * @param duration 持续时间（毫秒）
     * @param nowMillis 当前时间（毫秒），由调用方传入，pojo 不触达系统时间源
     */
    public AttributeModifier(String id, String name, AttributeType attributeType,
        double value, double percentValue, long duration, long nowMillis) {
        this.id = id;
        this.name = name;
        this.attributeType = attributeType;
        this.modifierType = ModifierType.MIXED;
        this.value = value;
        this.percentValue = percentValue;
        this.duration = duration;
        this.active = true;
        this.startTime = nowMillis;
        this.endTime = duration < 0 ? Long.MAX_VALUE : startTime + duration;
    }
}
