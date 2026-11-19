package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import java.io.Serializable;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 游戏对象基类（pojo 层）。
 *
 * <p>对应 C++ SSGameObject。只保留字段、构造器与 Lombok 访问器；
 * 位置/方向派生、距离计算与调试展示见 {@link GameObjectService}。
 */
@Getter
@Setter
public abstract class GameObject implements Serializable, InBattlePojo {
    private static final long serialVersionUID = 1L;

    // 基础属性
    /** 对象唯一 ID。 */
    private long objectId;

    /** 对象 UUID。 */
    private String objectUUID;

    /** 对象类型。 */
    private GameObjectType objectType;

    /** 所属阵营。 */
    private GameObjectCamp camp;

    /** 主人 GUID（如宠物的主人）。 */
    private long masterGuid;

    // 位置信息
    /** X 坐标。 */
    private double posX;

    /** Y 坐标。 */
    private double posY;

    /** Z 坐标。 */
    private double posZ;

    // 方向
    /** 方向向量 X。 */
    private float directionX;

    /** 方向向量 Y。 */
    private float directionY;

    /** 方向向量 Z。 */
    private float directionZ;

    // 生命周期
    /** 是否激活。 */
    private boolean active;

    /** 是否销毁。 */
    private boolean destroyed;

    /** 创建时间。 */
    private long createTime;

    /** 最后更新时间。 */
    private long lastUpdateTime;

    // 可见性
    /** 是否可见。 */
    private boolean visible;

    /** 可见范围。 */
    private long visibilityRange;

    /**
     * 构造游戏对象。
     *
     * @param objectId 对象唯一 ID
     * @param objectType 对象类型
     * @param camp 所属阵营
     */
    public GameObject(long objectId, GameObjectType objectType, GameObjectCamp camp) {
        this.objectId = objectId;
        this.objectUUID = UUID.randomUUID().toString();
        this.objectType = objectType;
        this.camp = camp;
        this.active = false;
        this.destroyed = false;
        this.visible = true;
        this.createTime = System.currentTimeMillis();
        this.lastUpdateTime = this.createTime;
        this.masterGuid = 0;
        // 对齐 C++ GetLightDistance() = 3000（SSGameUnit.h:154）
        this.visibilityRange = 3000;
    }
}
