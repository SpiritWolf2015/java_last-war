package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 技能模型公共前缀（移植 C++ SSkillEffectlBaseCfg，FBAll_Const.h:2298，1200 字节）。
 *
 * 各 SkillModel 派生配置共用这部分字段；eSkillModelType 在 C++ 里由加载函数硬编码，
 * 不由 XML 提供。
 */
public class SSkillModelBaseCfg {

    /** XML 属性 un32ID */
    public int skillModelID;
    /** 加载函数硬编码（C++ eSkillEffectType_*） */
    public int skillModelType;
    public boolean isCoolDown;
    public int triggerRate;
    public boolean ifAffectBuilding;
    public boolean ifAffectHero;
    public boolean ifAffectMonster;
    /** XML 无此键时取 1（C++ 默认） */
    public boolean isCanMove = true;
    public boolean isCanBreak = true;
    public int targetType;
    /** 仅 buff 表读取 */
    public int buffTarget;
    /** 仅 area 表读取 */
    public int releaseTimeDelay;
    /** 事件串解析结果，容量 16 */
    public final SNextSkillEffectCfg[] skillModelList = new SNextSkillEffectCfg[16];

    public SSkillModelBaseCfg() {
        for (int i = 0; i < skillModelList.length; i++) {
            skillModelList[i] = new SNextSkillEffectCfg();
        }
    }
}
