package com.gzc.just.play.last.war.sceneserver.goods;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 背包物品项 - 表示背包中的一个物品。
 *
 * <p>带不变量约束的 setter 与展示 / 复制方法为零调用死代码，按「SHALL NOT 迁移死代码」删除；
 * quantity / level 不生成 setter，避免 Lombok 纯赋值破坏原有下限约束。
 *
 * @author AI编程助手
 * @version 1.0
 * @since 2025-11-22
 */
@Getter
@Setter
public class InventoryItem implements InBattlePojo {

    private final int goodsId;

    @Setter(AccessLevel.NONE)
    private int quantity;

    @Setter(AccessLevel.NONE)
    private int level;              // 物品等级（装备可升级）

    private boolean equipped;       // 是否已装备

    private long obtainTime;        // 获得时间

    /**
     * 创建背包物品项
     *
     * @param goodsId 物品ID
     * @param quantity 数量
     */
    public InventoryItem(int goodsId, int quantity) {
        this.goodsId = goodsId;
        this.quantity = Math.max(1, quantity);
        this.level = 1;
        this.equipped = false;
        this.obtainTime = System.currentTimeMillis();
    }

    /**
     * 创建背包物品项（带等级）
     */
    public InventoryItem(int goodsId, int quantity, int level) {
        this.goodsId = goodsId;
        this.quantity = Math.max(1, quantity);
        this.level = level;
        this.equipped = false;
        this.obtainTime = System.currentTimeMillis();
    }

}
