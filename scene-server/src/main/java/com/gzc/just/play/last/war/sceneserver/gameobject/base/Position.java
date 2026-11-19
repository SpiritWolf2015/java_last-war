package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import lombok.Data;
import lombok.NoArgsConstructor;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 位置坐标类（pojo 层）。
 *
 * <p>只保留坐标字段与构造器，访问器与值语义由 Lombok 生成；距离与方向计算见 {@link PositionService}。
 */
@Data
@NoArgsConstructor
public class Position implements InBattlePojo {
    /** X 坐标。 */
    private double x;

    /** Y 坐标。 */
    private double y;

    /** Z 坐标。 */
    private double z;

    /**
     * 构造指定坐标的位置。
     *
     * @param x X 坐标
     * @param y Y 坐标
     * @param z Z 坐标
     */
    public Position(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
}
