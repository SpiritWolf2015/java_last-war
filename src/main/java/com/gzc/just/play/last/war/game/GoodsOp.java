package com.gzc.just.play.last.war.game;

/**
 * 物品操作枚举
 */
public enum GoodsOp {
    CREATE(0, "创建"),
    REMOVE(1, "移除"),
    OVERLAP_CHANGE(2, "堆叠变化"),
    MOVE(3, "移动"),
    COMPOSE(4, "合成");
    
    private final int value;
    private final String description;
    
    GoodsOp(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static GoodsOp fromValue(int value) {
        for (GoodsOp op : values()) {
            if (op.value == value) {
                return op;
            }
        }
        return CREATE; // 默认创建
    }
}
