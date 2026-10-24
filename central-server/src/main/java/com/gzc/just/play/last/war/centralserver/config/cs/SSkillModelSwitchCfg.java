package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 切换型技能模型（移植 C++ SSkillModelSwitchCfg，FBAll_Const.h:2650；对应 SkillCfg_switch.xml）。
 */
public class SSkillModelSwitchCfg extends SSkillModelBaseCfg {

    public int useMP;
    public int useHP;
    public int useCP;
    /** XML 键 PassEventID，逗号分隔，最多 16 */
    public final int[] passitiveEffectList = new int[16];
}
