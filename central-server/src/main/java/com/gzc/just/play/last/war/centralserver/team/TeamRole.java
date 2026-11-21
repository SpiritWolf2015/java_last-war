package com.gzc.just.play.last.war.centralserver.team;

/**
 * 队伍角色
 */
public enum TeamRole {
    LEADER("队长"),        // 队伍领导者
    VICE_LEADER("副队长"), // 副队长
    MEMBER("成员");        // 普通成员

    final String displayName;

    TeamRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
