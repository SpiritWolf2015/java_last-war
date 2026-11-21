package com.gzc.just.play.last.war.centralserver.match.mgr;

/** 对应 C++ `TeamStartMatch` 的返回码 */
public enum TeamStartMatchResult {
    OK, NO_TEAM,
    /** 有队员已停止匹配（C++ `eEC_MatchTeamateStoped`） */
    TEAMMATE_STOPPED,
    /** 队伍已在匹配中或不可匹配（C++ `IsCanMatch()==false`） */
    NOT_MATCHABLE, UNSUPPORTED_MATCH_TYPE, UNKNOWN_ERROR
}
