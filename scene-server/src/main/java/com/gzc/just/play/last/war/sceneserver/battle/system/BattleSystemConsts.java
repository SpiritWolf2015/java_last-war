package com.gzc.just.play.last.war.sceneserver.battle.system;

/** BattleSystemConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleSystemConsts {

    /** 对齐 C++ `eTips_SuperNPCBorn` = 3。 */
    public static final int TIPS_SUPER_NPC_BORN = 3;

    /** 对齐 C++ `eTips_NPCBorn` = 2。 */
    public static final int TIPS_NPC_BORN = 2;

    /** 对齐 C++ `eTips_ObjAppear` = 1。 */
    public static final int TIPS_OBJ_APPEAR = 1;

    /** 出兵失败时的最小重试间隔：配置间隔为 0 时兜底，保证不会每 tick 重试。 */
    public static final long SOLDER_BORN_RETRY_MIN_INTERVAL_MILLIS = 1000L;

    static final long ASSIST_WINDOW_MILLIS = 10_000L;

    public static final long WANT_USE_SKILL_MOVE_REFRESH_MS = 500L;

    public static final long STAND_ATTACK_COOLDOWN_TAIL_MS = 100L;

    /** 对齐 C++ EGuideHurtObjType。 */
    public static final int GUIDE_HURT_OBJ_ARROW = 1;

    public static final int GUIDE_HURT_OBJ_ALTAR = 2;

    public static final int GUIDE_HURT_OBJ_BASE = 3;

    /** 对齐 C++ EGuideAtkType。 */
    public static final int GUIDE_ATK_TYPE_SOLDIER = 1;

    public static final int GUIDE_ATK_TYPE_USER = 2;

    public static final int GUIDE_ATK_TYPE_ALL = 3;

    public static final long MOVE_SYNC_INTERVAL_MS = 100;

    public static final long SIGHT_SYNC_INTERVAL_MS = 200;

    /** 对齐 C++：500ms 一次全量更新；非全量 tick 仅更新敏感对象（降低 O(players*units) 的压力）。 */
    public static final long SIGHT_FULL_UPDATE_INTERVAL_MS = 500;

    /** 对齐 C++ `GetLightDistance() = 3000`（SSGameUnit.h:154）。 */
    public static final double DEFAULT_SIGHT_RANGE = 3000.0;

    public static final double MAX_SIGHT_RANGE = 3000.0;

    /** 对齐 C++ CheckRecover 泉水判定半径 500（SSGameUnit.cpp:134、SSBTreeCon_HeroInSpring.cpp:13）。 */
    public static final double SPRING_RECOVER_RADIUS = 500.0;

    /** 对齐 C++ `MaxHP * 20 / 100.0f`（SSGameUnit.cpp:136）：泉水中每秒补 20% 最大生命/法力。 */
    public static final double SPRING_RECOVER_RATIO = 0.20;
    /** 普通攻击技能 ID。 */
    public static final int NORMAL_ATTACK_SKILL_ID = 1001;
    /** 自动攻击移动指令刷新间隔。 */
    public static final long AUTO_ATTACK_MOVE_REFRESH_MS = 500L;

    private BattleSystemConsts() {
    }
}
