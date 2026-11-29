package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

/**
 * 英雄游戏逻辑常量：复活、Fury 与物品运行态的取值口径。
 *
 * <p>从 {@link Hero} 迁出，避免 {@code InBattlePojo} 里混排静态常量
 * （{@code BattleSession拆分开发规则.md} 4.1.2 J1）。常量值与 C++ 对齐注释逐字保留，
 * 调用语义不变；本类不声明四层契约，状态变更由就近 service / utils 承载。
 */
public final class HeroConsts {

    // ---- 复活：对齐 C++ 购买复活次数与价格 ----

    /** 初始可购买复活次数。 */
    public static final int BASE_REBORN_TIMES = 3;

    /** 首购复活价格。 */
    public static final int FIRST_BUY_REBORN_COST = 1;

    /** 第二次购买复活价格。 */
    public static final int SECOND_BUY_REBORN_COST = 5;

    /** 第三次购买复活价格。 */
    public static final int THIRD_BUY_REBORN_COST = 9;

    /** VIP 首购复活价格。 */
    public static final int VIP_FIRST_BUY_REBORN_COST = 3;

    // ---- Fury 运行时 ----

    /** Fury 空态。 */
    public static final int FURY_STATE_NULL = 0;

    /** Fury 满态。 */
    public static final int FURY_STATE_FULL = 1;

    /** Fury 释放态。 */
    public static final int FURY_STATE_RUN = 2;

    /** Fury 释放态持续时长（毫秒）。 */
    public static final long FURY_RUN_DURATION_MS = 18_000L;

    // ---- 物品运行态：对齐 C++ SGoodsRunTimeData ----

    /** 物品槽位空闲态。 */
    public static final int GOODS_STATE_FREE = 0;

    /** 物品特殊标记：无效但不销毁。 */
    public static final int GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY = -2;

    /** 物品特殊标记：无限使用。 */
    public static final int GOODS_SPECIFICA_FLAG_INFINITE_USE = -1;

    /** 物品特殊标记：无特殊标记。 */
    public static final int GOODS_SPECIFICA_FLAG_NO_SPECIFICAL = 0;

    /** 物品特殊标记：待处理。 */
    public static final int GOODS_SPECIFICA_FLAG_PENDING = 1;

    private HeroConsts() {
    }
}
