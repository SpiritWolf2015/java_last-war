package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import lombok.Data;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 三维向量（pojo 层）。
 *
 * <p>只保留坐标字段、常量与构造器，访问器与值语义由 Lombok 生成；
 * 向量运算与调试展示见 {@code Vector3Service}。
 */
@Data
public class Vector3 implements InBattlePojo {

    public static final Vector3 ZERO = new Vector3(0.0, 0.0, 0.0);

    public static final Vector3 ONE = new Vector3(1.0, 1.0, 1.0);

    public static final Vector3 UP = new Vector3(0.0, 1.0, 0.0);

    public static final Vector3 DOWN = new Vector3(0.0, -1.0, 0.0);

    public static final Vector3 RIGHT = new Vector3(1.0, 0.0, 0.0);

    public static final Vector3 LEFT = new Vector3(-1.0, 0.0, 0.0);

    public static final Vector3 FORWARD = new Vector3(0.0, 0.0, 1.0);

    public static final Vector3 BACKWARD = new Vector3(0.0, 0.0, -1.0);

    /** X 分量。 */
    public double x;

    /** Y 分量。 */
    public double y;

    /** Z 分量。 */
    public double z;

    public Vector3() {
        this(0.0, 0.0, 0.0);
    }

    public Vector3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
}
