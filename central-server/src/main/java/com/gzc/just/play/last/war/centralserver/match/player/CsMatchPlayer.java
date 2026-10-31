package com.gzc.just.play.last.war.centralserver.match.player;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;

/**
 * CentralServer 侧的匹配玩家实现。
 *
 * 对应 C++ `IMatchPlayer` 在 CentralServer 中的具体形态（`CCSUser` 的匹配视图）：
 * 持有玩家数据与下发通道，`postMsgToGc` 经 `CSToGS::OrderPostToGC`(24581) 由 GateServer
 * 转发给客户端（与 `MatchmakingService` 里既有回包路径一致）。
 */
public class CsMatchPlayer implements MatchPlayer {

    private static final Logger logger = LoggerFactory.getLogger(CsMatchPlayer.class);

    private final long userId;
    private final String nickname;
    private final int headId;
    private final int level;
    /** 客户端在 GateServer 上的 net id，对应 proto 的 gcnid */
    private final int nsid;
    /** 非 final：重连时更新，避免重建实例导致 teamId 等匹配态丢失 */
    private ChannelHandlerContext gateCtx;

    /** 对应 C++ `IMatchPlayer::m_pUser`：战斗状态（`GetUserBattleInfoEx()`）由它取得 */
    private final User user;

    private int teamId;
    private boolean master;

    public CsMatchPlayer(long userId, String nickname, int headId, int level, int nsid,
                         ChannelHandlerContext gateCtx, User user) {
        this.userId = userId;
        this.nickname = nickname == null ? "" : nickname;
        this.headId = headId;
        this.level = level;
        this.nsid = nsid;
        this.gateCtx = gateCtx;
        this.user = user;
    }

    public int getNsid() {
        return nsid;
    }

    public ChannelHandlerContext getGateCtx() {
        return gateCtx;
    }

    /** 重连后更新下发通道 */
    public void updateGateCtx(ChannelHandlerContext ctx) {
        this.gateCtx = ctx;
    }

    @Override
    public long getUserId() {
        return userId;
    }

    @Override
    public String getNickname() {
        return nickname;
    }

    @Override
    public int getHeadId() {
        return headId;
    }

    @Override
    public int getLevel() {
        return level;
    }

    @Override
    public int getMatchTeamId() {
        return teamId;
    }

    @Override
    public void setMatchTeamId(int teamId) {
        this.teamId = teamId;
    }

    /** 对应 C++ `pPlayer->m_pUser->GetUserBattleInfoEx()` */
    @Override
    public UserBattleInfo getBattleInfo() {
        return user.getBattleInfo();
    }

    @Override
    public boolean isMaster() {
        return master;
    }

    @Override
    public void setMaster(boolean master) {
        this.master = master;
    }

    @Override
    public void postMsgToGc(int msgId, byte[] payload) {
        if (gateCtx == null || gateCtx.channel() == null || !gateCtx.channel().isActive()) {
            logger.warn("[CsMatchPlayer] cannot post msgId={} to userId={}: gate channel inactive", msgId, userId);
            return;
        }
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                    .setGcnid(nsid)
                    .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                    .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                    .addUsernetinfo(userNetInfo)
                    .setOthermsgid(msgId)
                    .setOthermsg(com.google.protobuf.ByteString.copyFrom(payload))
                    .build();
            NetUtils.sendMsg(gateCtx.channel(), CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            logger.error("[CsMatchPlayer] failed to post msgId={} to userId={} nsid={}", msgId, userId, nsid, e);
        }
    }
}
