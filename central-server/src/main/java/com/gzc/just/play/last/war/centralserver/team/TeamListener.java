package com.gzc.just.play.last.war.centralserver.team;

/**
 * 队伍监听器接口
 */
public interface TeamListener {
    void onTeamCreated(Team team);

    void onTeamDisbanded(Team team);

    void onInvitationSent(TeamInvitation invitation);

    void onPlayerJoinedTeam(Team team, long playerId);

    void onPlayerLeftTeam(Team team, long playerId);
}
