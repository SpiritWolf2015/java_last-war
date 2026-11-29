package com.gzc.just.play.last.war.sceneserver.battle.entry;

/** BattleEntryConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleEntryConsts {

    public static final int ERR_OK = 0;

    public static final int ERR_INVALID_BATTLE = 2;

    public static final int ERR_JOIN_FAILED = 3;

    /**
     * 机器人英雄池不可用时的兜底常量。
     *
     * <p>注意：它不是「地图默认英雄」。C++ 的地图默认英雄按 mapId 取自
     * {@code SS_userHero.xml}（见 {@link UserHeroConfigManager}），且只用于真实玩家未选英雄的场景；
     * 机器人走 {@code RandomPickHero}，两者不同源。</p>
     */
    public static final int DEFAULT_HERO_TYPE_ID = 10001;

    /** seed 非正时回退的稳定种子：保证同一现场仍可复现，而不是退化成不可回放的随机。 */
    public static final long FALLBACK_SEED = 20240601L;

    private BattleEntryConsts() {
    }
}
