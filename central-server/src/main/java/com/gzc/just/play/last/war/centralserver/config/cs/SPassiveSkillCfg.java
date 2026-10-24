package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 被动技能配置（移植 C++ SSPassiveSkilllCfg，FBAll_Const.h:2551；
 * 对应 SkillCfg_passitive.xml）。
 */
public class SPassiveSkillCfg {

    /** XML 属性 un32ID */
    public int passiveSkillID;
    public int releaseWay;
    public int upgradeLevel;
    public int useMP;
    public int useHP;
    public int useCP;
    public int cooldown;
    /** XML 键 eTriggerWay，逗号分隔，最多 64 */
    public final int[] triggerType = new int[64];
    public int triggerRate;
    public int triggerInterval;
    /** XML 键 bIfTriggerByBuilding */
    public boolean ifAffectBuilding;
    /** XML 键 bIfTriggerByHero */
    public boolean ifAffectHero;
    /** XML 键 bIfTriggerByMonster */
    public boolean ifAffectMonster;
    /** XML 键 eEffectiveAttackWay */
    public int rangeType;
    public int passiveSkillTargetType;
    /** XML 键 bIfRemoveWhenDie */
    public boolean ifEffectOnDis;
    /** XML 键 PassitiveEventID，逗号分隔，最多 16 */
    public final int[] passitiveEffectList = new int[16];
    public boolean ifHasStartEffect;
    public boolean ifHasReleaseEffect;
    public boolean ifSendColdDown;

    /** XML 键 StartEventID */
    public final SNextSkillEffectCfg[] startSkillModelList = new SNextSkillEffectCfg[16];
    /** XML 键 EndEventID */
    public final SNextSkillEffectCfg[] endSkillModelList = new SNextSkillEffectCfg[16];
    /** XML 键 EventID */
    public final SNextSkillEffectCfg[] skillModelList = new SNextSkillEffectCfg[16];

    public SPassiveSkillCfg() {
        for (int i = 0; i < 16; i++) {
            startSkillModelList[i] = new SNextSkillEffectCfg();
            endSkillModelList[i] = new SNextSkillEffectCfg();
            skillModelList[i] = new SNextSkillEffectCfg();
        }
    }
}
