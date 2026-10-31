package com.gzc.just.play.last.war.common.config.cs;

/**
 * 被动效果配置（移植 C++ SSPassiveEffectCfg_BloodSeek / _Rebound / _Relive，
 * FBAll_Const.h:2589 / 2597 / 2605；对应 SkillCfg_bloodseek / rebound / relive）。
 *
 * 三张表字段结构相近：bloodseek 与 rebound 为 5 个 int32，relive 为 6 个 int32，
 * 这里合并为一个 POJO，未使用的字段保持 0。
 */
public class SPassiveEffectCfg {

    /** XML 属性 un32ID */
    public int passitiveEffectID;

    /** bloodseek / rebound */
    public int baseValue;

    /** XML 键 n32HarmRate */
    public int percent;

    /** XML 键 n32TargetLifeRate */
    public int targetHealthPercent;

    /** XML 键 n32SelfLifeRate */
    public int selfHealthPercent;

    /** relive 专用 */
    public int waitMilSec;

    public int baseHP;

    public int percentHP;

    public int baseMP;

    public int percentMP;
}
