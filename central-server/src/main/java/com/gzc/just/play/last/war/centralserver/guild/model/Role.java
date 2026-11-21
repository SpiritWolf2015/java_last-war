package com.gzc.just.play.last.war.centralserver.guild.model;

/** 公会成员角色。 */
public enum Role {
    LEADER, DEPUTY, OFFICER, MEMBER;

    public int getPriority() {
        return ordinal();
    }
}
