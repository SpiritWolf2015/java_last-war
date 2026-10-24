package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * Buff 型技能模型（移植 C++ SSkillModelBufCfg，FBAll_Const.h:2428；对应 SkillCfg_buff.xml）。
 *
 * 有三组事件串：StartEventID / IntervalEventID / EndEventID。
 */
public class SSkillModelBufCfg extends SSkillModelBaseCfg {

    public int useMp;
    public int useHp;
    public int useCP;
    public int buffType;
    /** XML 键 eEffect0LastTick */
    public int effectLastTick;
    /** XML 键 eEffect0EffectInterval */
    public int effectInterval;
    public int replaceType;
    /** XML 键 n32RepeatTimes */
    public int replaceTimes;
    /** XML 键 n32RejectID */
    public int rejectId;
    /** XML 键 n32ReplaceID */
    public int replaceId;
    /** XML 键 bEffect0ClearWhenDie */
    public boolean ifClearAtDie;
    /** XML 键 eFlyEffectID */
    public int flyEffectID;
    public final SEffectInfo effectInfo = new SEffectInfo();

    public final SNextSkillEffectCfg[] startModelList = new SNextSkillEffectCfg[16];
    public final SNextSkillEffectCfg[] intervalModelList = new SNextSkillEffectCfg[16];
    public final SNextSkillEffectCfg[] endModelList = new SNextSkillEffectCfg[16];

    public SSkillModelBufCfg() {
        for (int i = 0; i < 16; i++) {
            startModelList[i] = new SNextSkillEffectCfg();
            intervalModelList[i] = new SNextSkillEffectCfg();
            endModelList[i] = new SNextSkillEffectCfg();
        }
    }
}
