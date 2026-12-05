package com.gzc.just.play.last.war.centralserver.config;

/** AI 名字与头像配置常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class AiRobotNameCfgConsts {

    /** 与 C++ 一致：相对工作目录的 ./CSConfig/AiRobotName.txt，此处放 classpath 下（已转 UTF-8）。 */
    public static final String AI_ROBOT_NAME_CFG_PATH = "CSConfig/AiRobotName.txt";

    /** 与 C++ 一致：相对工作目录的 ./CSBattleMgr/HeadSelect.xml，此处放 classpath 下。 */
    public static final String HEAD_SELECT_CFG_PATH = "CSBattleMgr/HeadSelect.xml";

    /** C++ CSBattle.cpp:84 的同场名字最大重试次数。 */
    public static final int MAX_NAME_RETRY_TIMES = 32;

    /** C++ CSCfgMgr.cpp:2474 的去重后名字数告警阈值。 */
    public static final int MIN_DISTINCT_NAMES_WARNING = 10;

    /** C++ CSBattle.cpp:96 的空名字表兜底。 */
    public static final String AI_NAME_FALLBACK = "AI";

    /** C++ 名字表分隔符（boost::algorithm::is_any_of(",")）。 */
    public static final String NAME_SEPARATOR = ",";

    private AiRobotNameCfgConsts() {
    }
}
