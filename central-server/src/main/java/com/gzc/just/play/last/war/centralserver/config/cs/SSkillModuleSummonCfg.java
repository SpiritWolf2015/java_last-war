package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 召唤型技能模型（移植 C++ SSkillModuleSummonCfg，FBAll_Const.h:2487；对应 SkillCfg_summon.xml）。
 */
public class SSkillModuleSummonCfg extends SSkillModelBaseCfg {

    public int useMp;
    public int useHp;
    public int useCP;
    public int summonType;
    public int summonWayType;
    /** XML 键 summonID，逗号分隔，最多 5 */
    public final int[] npcId = new int[5];
    /** XML 键 n32SummonNum，逗号分隔，最多 5 */
    public final int[] summonNum = new int[5];
    public int distance;
    /** XML 键 eLifeTime */
    public int lifeTime;
}
