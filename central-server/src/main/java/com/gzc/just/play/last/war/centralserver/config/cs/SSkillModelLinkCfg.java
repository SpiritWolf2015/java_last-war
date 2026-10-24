package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 链接型技能模型（移植 C++ SSkillModelLinkCfg，FBAll_Const.h:2691；对应 SkillCfg_links.xml）。
 */
public class SSkillModelLinkCfg extends SSkillModelBaseCfg {

    public int useMP;
    public int useHP;
    public int useCP;
    public boolean ifCanBeBreak;
    /** XML 键 eStartingPoint */
    public int startPointType;
    /** XML 键 bIsMoveBreak */
    public boolean ifMoveBreak;
    public int farthestDistance;
    public int lastTime;

    /** XML 键 BreakEventID */
    public final SNextSkillEffectCfg[] breakModelList = new SNextSkillEffectCfg[16];
    /** XML 键 TimeOverEventID */
    public final SNextSkillEffectCfg[] finishModelList = new SNextSkillEffectCfg[16];

    public SSkillModelLinkCfg() {
        for (int i = 0; i < 16; i++) {
            breakModelList[i] = new SNextSkillEffectCfg();
            finishModelList[i] = new SNextSkillEffectCfg();
        }
    }
}
