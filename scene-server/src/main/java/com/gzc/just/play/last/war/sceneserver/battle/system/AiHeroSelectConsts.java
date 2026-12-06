package com.gzc.just.play.last.war.sceneserver.battle.system;

/** AI 选英雄阶段的随机参数（对齐 C++ CSSBattle::CheckSelectHeroTimeout, SSBattle.cpp:206-285）。 */
public final class AiHeroSelectConsts {

    /** 随机种子区间下界，对应 C++ uniform_int_distribution(10001, 99999)。 */
    public static final int RANDOM_MIN = 10001;

    /** 随机种子区间长度。 */
    public static final int RANDOM_RANGE = 89999;

    /** 首次选英雄延时上界，对应 C++ randomNum % 9000。 */
    public static final int FIRST_DELAY_BOUND = 9000;

    /** 试选次数阈值除数，对应 C++ tAiNextSelectHeroTime % 5。 */
    public static final int CHOOSE_TIMES_DIVISOR = 5;

    /** 试选后下一次延时下界，对应 C++ uniform_int_distribution(1000, 5000)。 */
    public static final int RETRY_MIN_DELAY = 1000;

    /** 试选后下一次延时区间长度。 */
    public static final int RETRY_RANGE = 4001;

    private AiHeroSelectConsts() {
    }
}
