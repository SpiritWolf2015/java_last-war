package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.ArrayList;
import java.util.List;

/**
 * 英雄购买配置（移植 C++ SHeroBuyCfg，CSUserDBDataStruct.h:205）。
 *
 * 仅 CentralServer 本地使用（商城与解锁判定），不下发 SceneServer。
 * 免费英雄判定：sConsumeList 中存在 type == eConsumeType_Free(0) 的条目。
 */
public class SHeroBuyCfg {

    /** XML 属性 un32ID，即商品 id */
    public int commodityID;
    /** XML 键 UnlockHeroID */
    public int heroID;
    /** XML 键 HeroKind，逗号分隔，最多 3 */
    public final int[] heroKind = new int[3];
    public boolean showHot;
    /** XML 键 DefaultSkin */
    public int defaultSkin;
    /** XML 键 OnSaleSkins */
    public int onSaleSkins;
    /** XML 键 Time（小时；-1 表示永久） */
    public long useTimeSpan;
    public boolean showInShop;
    /** XML 键 un8ConsumeType 与 n32Price 按位配对 */
    public final List<ConsumeStruct> consumeList = new ArrayList<>();

    /** 消耗项（C++ ConsumeStruct：消耗类型 + 价格） */
    public static class ConsumeStruct {
        /** EConsumeType：0 = eConsumeType_Free（免费） */
        public int type;
        public int price;

        public ConsumeStruct(int type, int price) {
            this.type = type;
            this.price = price;
        }

        public boolean isFree() {
            return type == CONSUME_TYPE_FREE;
        }
    }

    public static final int CONSUME_TYPE_FREE = 0;

    public boolean hasFreeConsume() {
        for (ConsumeStruct consume : consumeList) {
            if (consume.isFree()) {
                return true;
            }
        }
        return false;
    }
}
