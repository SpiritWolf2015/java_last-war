package com.gzc.just.play.last.war.common.config.cs;

/**
 * 技能配置（移植 C++ SSNewSkillCfg，FBAll_Const.h:2392；对应 SkillCfg_manager.xml）。
 */
public class SSNewSkillCfg {

    /** XML 属性 un32ID */
    public int skillID;

    /** XML 键 SkillType */
    public int skillType;

    public int upgradeLevel;

    /** XML 键 bIfNormalAttack */
    public boolean ifNomalAttack;

    public boolean isConsumeSkill;

    public int releaseWay;

    public int useMP;

    public int useHP;

    /** XML 键 n32UseCP，×1000 */
    public int useCP;

    /** XML 键 n32PrepareTime */
    public int prepareMilsec;

    /** XML 键 n32ReleaseTime */
    public int releaseMilsec;

    public int skillLastTime;

    public int coolDown;

    /** XML 键 n32ReleaseDistance */
    public float releaseDist;

    public int useWay;

    public int triggerRate;

    public boolean ifAffectBuilding;

    public boolean ifAffectHero;

    public boolean ifAffectMonster;

    /** XML 键 bIsCheckTargetSta */
    public boolean ifCheckTarState;

    public int skillTargetCate;

    /** XML 键 bIsInstant */
    public boolean ifImpact;

    /** XML 键 EventID */
    public SNextSkillEffectCfg[] skillModelList = new SNextSkillEffectCfg[16];

    public SSNewSkillCfg() {
        for (int i = 0; i < skillModelList.length; i++) {
            skillModelList[i] = new SNextSkillEffectCfg();
        }
    }
}
