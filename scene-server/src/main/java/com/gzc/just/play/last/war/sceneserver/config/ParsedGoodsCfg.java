package com.gzc.just.play.last.war.sceneserver.config;

/** ParsedGoodsCfg（自 UnitConfigManager 拆分出的顶层类型）。 */
public final class ParsedGoodsCfg {
    final int goodsTypeId;

    final GoodsBuyConfig goodsCfg;

    ParsedGoodsCfg(int goodsTypeId, GoodsBuyConfig goodsCfg) {
        this.goodsTypeId = goodsTypeId;
        this.goodsCfg = goodsCfg;
    }
}
