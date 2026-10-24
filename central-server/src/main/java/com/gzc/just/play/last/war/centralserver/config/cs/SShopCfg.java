package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 商店配置（移植 C++ SShopCfg，FBAll_Const.h:2132）。
 *
 * C++ 数组容量为 512，但 LoadShopCfg 的写法导致只有前 5 个槽位被写入（每页一个槽），
 * 且同一页内后一个元素覆盖前一个——实际生效的是每页列表的最后一个元素。
 * 这里忠实复刻该行为，并在 CsCfgManager 中注明为 C++ 侧的既有缺陷。
 */
public class SShopCfg {

    /** XML 属性 n32ShopID */
    public int eOT;
    public final GoodCPInfo[] goodCPInfo = new GoodCPInfo[512];

    {
        for (int i = 0; i < goodCPInfo.length; i++) {
            goodCPInfo[i] = new GoodCPInfo();
        }
    }

    /** 商店条目（C++ SGoodCPInfo：物品 id、消耗类型、消耗值） */
    public static class GoodCPInfo {
        public int goodsID;
        public int cpType;
        public int cpCost;
    }
}
