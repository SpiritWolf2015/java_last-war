package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 净化型技能模型（移植 C++ SSkillModelPurificationCfg，FBAll_Const.h:2670；
 * 对应 SkillCfg_purification.xml）。
 */
public class SSkillModelPurificationCfg extends SSkillModelBaseCfg {

    public int useMP;
    public int useHP;
    public int useCP;
    /** XML 键 ePurifyWay */
    public int purType;
    /** XML 键 ParameterList，逗号分隔，最多 16 */
    public final int[] purParameters = new int[16];
    /** XML 键 n32PurifyMaxCount */
    public int maxNum;
}
