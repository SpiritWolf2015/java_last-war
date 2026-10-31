package com.gzc.just.play.last.war.common.config.cs;

/**
 * 范围型技能模型（移植 C++ SSkillModelRangeCfg，FBAll_Const.h:2457；对应 SkillCfg_area.xml）。
 */
public class SSkillModelRangeCfg extends SSkillModelBaseCfg {

    public int useMp;

    public int useHp;

    public int useCP;

    /** XML 键 eAoeType */
    public int skillAOECate;

    public int rangeInterval;

    public int rangeTimes;

    /** XML 键 n32Range */
    public int skillShapeType;

    public int rangePar1;

    public int rangePar2;

    /** XML 键 n32EffectObjNum */
    public int maxEffectObj;

    /** XML 键 eLifeTime */
    public int lifeTime;

    /** XML 键 n32ReleaseDistance */
    public int releaseDist;

    /** XML 键 attackEffect */
    public String attackEffect = "";

    public boolean ifHasEffect;
}
