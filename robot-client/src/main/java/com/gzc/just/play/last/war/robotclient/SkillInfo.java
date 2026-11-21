package com.gzc.just.play.last.war.robotclient;

/**
 * 技能信息
 */
public class SkillInfo {
    public final int skillId;

    public final String skillName;

    public final int level;

    public final int manaCost;

    public SkillInfo(int skillId, String skillName, int level, int manaCost) {
        this.skillId = skillId;
        this.skillName = skillName;
        this.level = level;
        this.manaCost = manaCost;
    }
}
