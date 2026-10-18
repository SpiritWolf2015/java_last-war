package com.gzc.just.play.last.war.centralserver.match.team;

/**
 * 匹配系统中的玩家视图。
 *
 * 移植 C++ `IMatchPlayer`（`CentralServer/CSBattleMgr/BattleMatcher/CMatchTeam.h`）：
 * 原件中 `IMatchPlayer` 持有 `m_pUser` / `m_MatchTeamId` / `bIfMaster`，
 * 并通过 `m_pUser->PostMsgToGC` 下发消息。这里把「下发消息」抽象为
 * `postMsgToGc`，由 CentralServer 侧按 `CSToGS.OrderPostToGC` 实现。
 */
public interface MatchPlayer {

    /** 对应 C++ `pPlayer->m_pUser->GetGUID()` */
    long getUserId();

    String getNickname();

    /** 对应 C++ `GetHeadID()` */
    int getHeadId();

    /** 对应 C++ `GetUserLv()` */
    int getLevel();

    int getMatchTeamId();

    void setMatchTeamId(int teamId);

    /** 对应 C++ `bIfMaster` */
    boolean isMaster();

    void setMaster(boolean master);

    /**
     * 向该玩家下发一条客户端消息，对应 C++ `pPlayer->m_pUser->PostMsgToGC(msg, msgid)`。
     */
    void postMsgToGc(int msgId, byte[] payload);
}
