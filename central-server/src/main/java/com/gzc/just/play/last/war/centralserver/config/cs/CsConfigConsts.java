package com.gzc.just.play.last.war.centralserver.config.cs;

/** CsConfigConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class CsConfigConsts {

    /** C++ conf/CSConfig/CSGlobalCfg.cfg 线上实测：SS 六路功能开关取值为 1。 */
    public static final int SS_FUNC_SWITCH_ON = 1;

    /** C++ conf/CSConfig/CSGlobalCfg.cfg 线上实测：SS_log_refshtime=120000。 */
    public static final int SS_LOG_REFRESH_TIME_MILLIS = 120000;

    public static final String HERO_CFG_PATH = "CSBattleMgr/HeroCfg.xml";

    public static final String NPC_CFG_PATH = "CSBattleMgr/NPCCfg.xml";

    public static final String ITEM_CFG_PATH = "CSBattleMgr/ItemCfg.xml";

    public static final String COMBINE_CFG_PATH = "CSBattleMgr/CombineCfg.xml";

    public static final String SHOP_CFG_PATH = "CSBattleMgr/ShopCfg.xml";

    public static final String ROBOT_AI_CFG_PATH = "CSBattleMgr/RobotAICfg.xml";

    public static final String ROBOT_PATH_CFG_PATH = "CSBattleMgr/RobotPath.xml";

    /** 每行配置的千倍换算（C++ 里 CP/恢复类字段按千分之一存储） */
    public static final int SCALE_1000 = 1000;

    /** 商店页数（C++ n32PageNum 1..5） */
    public static final int SHOP_PAGE_NUM = 5;

    public static final int NPC_CATE_WIDE_ANIMAL = 1;

    public static final int NPC_CATE_SOLIDER = 2;

    public static final String DIR = "CSBattleMgr/NewSkill/";

    /** C++ ESkillEffectType（FBAll_Const.h:2283） */
    public static final int TYPE_NONE = 0;

    public static final int TYPE_CACULATE = 1;

    public static final int TYPE_EMIT = 2;

    public static final int TYPE_RANGE = 3;

    public static final int TYPE_LEADING = 4;

    public static final int TYPE_SUMMON = 5;

    public static final int TYPE_MOVE = 6;

    public static final int TYPE_SWITCH = 7;

    public static final int TYPE_PURIFICATION = 8;

    public static final int TYPE_LINK = 9;

    public static final int TYPE_BUF = 10;

    public static final String HERO_BUY_CFG_PATH = "CSBattleMgr/IAPShop/HeroBuyCfg.xml";

    public static final String HERO_CHOOSE_CFG_PATH = "CSBattleMgr/HeroChooseCfg.xml";
    /** C++ CCSCfgMgr::LoadInvalidWordCfg 的 ./CSConfig/NamedFilterWorld.ini，此处放 classpath 下。 */
    public static final String INVALID_WORD_CFG_PATH = "CSConfig/NamedFilterWorld.ini";

    /** C++ c_MaxHeroClientMatch：商品 id 小于该值时进入 heroID → cfg 的反查表 */
    public static final int MAX_HERO_CLIENT_MATCH = 101000;

    /** C++ CCSCfgMgr::LoadDevUnlockCfg 的 ./CSConfig/DevUnlockCfg.xml，此处放 classpath 下。 */
    public static final String DEV_UNLOCK_CFG_PATH = "CSConfig/DevUnlockCfg.xml";

    /** C++ CCSCfgMgr::LoadGuideBattleEndAward 的 ./CSBattleMgr/CS_Award.xml，此处放 classpath 下。 */
    public static final String GUIDE_AWARD_CFG_PATH = "CSBattleMgr/CS_Award.xml";

    private CsConfigConsts() {
    }
}
