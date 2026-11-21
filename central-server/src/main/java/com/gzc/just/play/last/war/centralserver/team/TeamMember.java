package com.gzc.just.play.last.war.centralserver.team;

/**
 * 队伍成员
 */
public class TeamMember {
    public long playerId;

    public String playerName;

    public TeamRole role;

    public long joinTime;

    public TeamMember(long playerId, String playerName, TeamRole role) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.role = role;
        this.joinTime = System.currentTimeMillis();
    }
}
