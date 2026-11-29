package com.gzc.just.play.last.war.centralserver.config;

/** MapLogicCfgConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class MapLogicCfgConsts {

    /** 与 C++ 一致：相对工作目录的 ./CSBattleMgr/MapLoadCfg.xml，此处放 classpath 下 */
    public static final String CFG_PATH = "CSBattleMgr/MapLoadCfg.xml";

    /** 与 C++ 一致：teamcount[10] */
    public static final int TEAM_COUNT_BUFF_SIZE = 10;

    private MapLogicCfgConsts() {
    }
}
