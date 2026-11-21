package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.List;

/** GoodsBuyConfig（自 UnitConfigManager 拆分出的顶层类型）。 */
public final class GoodsBuyConfig {
    public int goodsTypeId;

    public int skillId;

    public int useTimes;

    public int cpCostType;

    public int cpCost;

    public boolean canBuyWhenDead;

    public boolean usedDestroy;

    public boolean usedAfterBuyed;

    public boolean uniqueId;

    public int overlapTimes;

    public int uniqueTypeId;

    public int combineCpCost;

    public int downChild1Type;

    public int downChild2Type;

    public List<GoodsEffectConfig> effects = new ArrayList<>();

    public List<Integer> passiveSkillIds = new ArrayList<>();

    public List<GoodsComposeUpConfig> upComposeList = new ArrayList<>();
}
