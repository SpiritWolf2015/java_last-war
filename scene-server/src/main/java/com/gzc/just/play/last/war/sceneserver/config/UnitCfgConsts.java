package com.gzc.just.play.last.war.sceneserver.config;

/** UnitCfgConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class UnitCfgConsts {

    /**
     * 对齐 C++ `ENPCCate`：`eNPCCate_Building = 3`（`FBAll_Const.h:1128-1132`）。
     *
     * 建筑判定不能只看这一层：商店（21002）的 npcCate 也是 3，必须再判 npcCateChild。
     */
    public static final int NPC_CATE_BUILDING = 3;

    /**
     * 对齐 C++ `ENPCCateChild`：`eNPCChild_BUILD_Altar = 10`（`FBAll_Const.h:1101-1113`）。
     */
    public static final int NPC_CATE_CHILD_ALTAR = 10;

    /**
     * `baseFp` 是 C++ `SFightProperty` 的内存镜像，下标按 struct 声明顺序（不是 EEffectCate 枚举下标）。
     * 顺序见 `CsCfgCodecs#putFightProperty`：phyAtt/magicAtt/phyDef/magicDef/moveSpeed/attackSpeed/
     * attackDist/maxHP/maxMP/hpRecover/...
     */
    static final int FP_INDEX_MOVE_SPEED = 4;

    static final int FP_INDEX_MAX_HP = 7;

    static final int FP_INDEX_MAX_MP = 8;

    /** 对齐 C++ SFightProperty::n32AttackDist 在 struct 里的下标（toFightPropertyArray 下标 6）。 */
    static final int FP_INDEX_ATTACK_DIST = 6;

    /** 对齐 C++ SFightProperty::n32ReliveSecond 在 struct 里的下标（UnitConfigManager.toFightPropertyArray 下标 11）。 */
    static final int FP_INDEX_RELIVE_SECOND = 11;

    /**
     * 对齐 C++ `ENPCCateChild`：`eNPCChild_BUILD_Base = 11`（`FBAll_Const.h:1101-1113`）。
     *
     * C++ 的基地判定只看子类型（`SSBattle_Func.cpp:316`），从不硬编码 npcTypeId——
     * 硬编码会漏掉另一批地图的基地（如 21020/21021）。
     */
    public static final int NPC_CATE_CHILD_BASE = 11;

    /** 对齐 C++ `ENPCCateChild`：`eNPCChild_Summon = 20`（FBAll_Const.h:1113）。 */
    public static final int NPC_CATE_CHILD_SUMMON = 20;

    /** 对齐 C++ `ENPCCateChild`：`eNPCChild_Summon_End = 30`（FBAll_Const.h:1114）。 */
    public static final int NPC_CATE_CHILD_SUMMON_END = 30;

    /** 机器人可选英雄池的 eOT 区间（C++ AddHeroCfg：eOT >= 10000 && eOT < 15000） */
    public static final int ROBOT_HERO_EOT_MIN = 10000;

    public static final int ROBOT_HERO_EOT_MAX = 15000;

    public static final int FIGHT_PROPERTY_FIELD_COUNT = 20;

    private UnitCfgConsts() {
    }
}
