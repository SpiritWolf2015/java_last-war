package com.gzc.just.play.last.war.sceneserver.skill;

/** SkillConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class SkillConsts {

    public static final int MOVE_TYPE_HOME = 1;

    public static final int MOVE_TYPE_ABSOLUTE = 2;

    public static final int MOVE_TYPE_OPPOSITE = 3;

    public static final int MOVED_TARGET_TARGET = 2;

    public static final int MOVE_TO_HIT_ANGER = 0;

    public static final int MOVE_TO_SELF = 1;

    public static final int MOVE_TO_TARGET = 2;

    public static final int MOVE_TO_TARGET_ANGER = 3;

    public static final int MOVE_TO_MASTER_ANGER = 4;

    public static final int MOVE_TO_SKILL_TARGET = 5;

    public static final float RELEASE_RANGE_HEARTBEAT_BUFFER = 1000.0f;

    private SkillConsts() {
    }
}
