package com.gzc.just.play.last.war.sceneserver.config;

/** ShopCfg（自 ShopConfigManager 拆分出的顶层类型）。 */
public class ShopCfg {

    /** 商品子项上限（对齐宿主常量）。 */
    static final int MAX_GOODS_CHILD_NUM = 512;
    public int eOT;

    public final int[] goodsId = new int[MAX_GOODS_CHILD_NUM];

    public final int[] cpType = new int[MAX_GOODS_CHILD_NUM];

    public final int[] cpCost = new int[MAX_GOODS_CHILD_NUM];
}
