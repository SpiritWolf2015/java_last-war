package com.gzc.just.play.last.war.common.config.cs;

/**
 * 位移型技能模型（移植 C++ SSkillModelMoveCfg，FBAll_Const.h:2633；对应 SkillCfg_move.xml）。
 */
public class SSkillModelMoveCfg extends SSkillModelBaseCfg {

    public int useMP;

    public int useHP;

    public int useCP;

    public int moveType;

    /** XML 键 eMovedTarget */
    public int movedTargetType;

    /** XML 键 eMoveToTarget */
    public int moveToTargetType;

    public int angle;

    public int distance;

    public int speed;
}
