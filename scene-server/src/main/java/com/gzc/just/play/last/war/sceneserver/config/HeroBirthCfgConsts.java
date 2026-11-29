package com.gzc.just.play.last.war.sceneserver.config;

/** HeroBirthCfgConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class HeroBirthCfgConsts {

    public static final String RESOURCE = "CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml";

    /** C++ 里地图 id 缺省/兜底都围绕 mapId 1001 展开（SS_HeroBirthConfig.xml 的第一组）。 */
    public static final int DEFAULT_MAP_ID = 1001;

    public static final int DEFAULT_CAMP = 1;

    private HeroBirthCfgConsts() {
    }
}
