package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.List;

/** GoodsBuyPlan（自 UnitConfigManager 拆分出的顶层类型）。 */
public final class GoodsBuyPlan {
    public GoodsBuyConfig originalGoods;

    public GoodsBuyConfig finalGoods;

    public int consumeCp;

    public int cpCostType;

    public boolean composed;

    public List<Integer> consumeSlots = new ArrayList<>();
}
