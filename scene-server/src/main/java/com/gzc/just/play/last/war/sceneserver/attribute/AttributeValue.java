package com.gzc.just.play.last.war.sceneserver.attribute;

import lombok.Data;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 属性值容器（pojo 层）。
 *
 * <p>只保留字段与构造器，访问器与值语义由 Lombok 生成；
 * 加成累加、百分比约束与最终值派生见 {@code AttributeValueService}。
 */
@Data
public class AttributeValue implements InBattlePojo {

    private final AttributeType type;

    private double baseValue;

    private double modificationValue;

    private double percentModification;

    /**
     * 创建属性值。
     *
     * @param type 属性类型
     * @param baseValue 基础值
     */
    public AttributeValue(AttributeType type, double baseValue) {
        this.type = type;
        this.baseValue = baseValue;
        this.modificationValue = 0;
        this.percentModification = 0;
    }
}
