package com.gzc.just.play.last.war.common.config.cs;

/**
 * 弹道型技能模型（移植 C++ SSkillModelEmitCfg，FBAll_Const.h:2333；对应 SkillCfg_emit.xml）。
 *
 * 目标类型键名为 EmitTarget（其它表为 eTargetType）。
 */
public class SSkillModelEmitCfg extends SSkillModelBaseCfg {

    /** C++ struct 中的消耗字段（XML 未配置，保持 0） */
    public int useMP;

    public int useHP;

    public int useCP;

    /** XML 键 EmitType */
    public int emitType;

    /** XML 键 FlySpeed */
    public int projFlySpeed;

    public int flyPar1;

    public int flyPar2;

    public int flyPar3;

    public boolean isPenetrate;

    /** XML 键 eLifeTime */
    public int projectileLifeTime;

    /** XML 键 eCollideRadius */
    public int projectileCollideRadius;

    public int projectileNum;

    /** XML 键 n32ProjEmitInter */
    public int projectileAngle;
}
