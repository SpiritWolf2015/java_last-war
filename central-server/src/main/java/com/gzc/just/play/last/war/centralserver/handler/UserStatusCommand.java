package com.gzc.just.play.last.war.centralserver.handler;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 用户资料写命令：把 8195 / 8286 / 8500 三个分支的动作链收口到中心服全局 actor 线程执行。
 */
public class UserStatusCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserStatusCommand.class);

    private static final int MSG_ID_COMPLETE_INFO = 8195;

    private static final int MSG_ID_CHANGE_NICK_NAME = 8286;

    private static final int MSG_ID_CHANGE_HEADER_ID = 8500;

    private final UserStatusService userStatusService;

    private final int otherMsgId;

    private final int nsid;

    private final ByteString otherMsg;

    private final ChannelHandlerContext ctx;

    /** 构造用户资料写命令。 */
    public UserStatusCommand(UserStatusService userStatusService, int otherMsgId, int nsid,
        ByteString otherMsg, ChannelHandlerContext ctx) {
        this.userStatusService = userStatusService;
        this.otherMsgId = otherMsgId;
        this.nsid = nsid;
        this.otherMsg = otherMsg;
        this.ctx = ctx;
    }

    @Override
    public void run() {
        if (otherMsgId == MSG_ID_COMPLETE_INFO) {
            handleCompleteInfo();
        } else if (otherMsgId == MSG_ID_CHANGE_NICK_NAME) {
            handleChangeNickName();
        } else if (otherMsgId == MSG_ID_CHANGE_HEADER_ID) {
            handleChangeHeaderId();
        }
    }

    private void handleCompleteInfo() {
        try {
            GCToCS.CompleteInfo completeInfo = GCToCS.CompleteInfo.parseFrom(otherMsg);
            userStatusService.handleCompleteUserInfo(nsid, completeInfo, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse CompleteInfo message", e);
        }
    }

    private void handleChangeNickName() {
        try {
            GCToCS.ChangeNickName msg = GCToCS.ChangeNickName.parseFrom(otherMsg);
            userStatusService.handleChangeNickName(nsid, msg, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse ChangeNickName message", e);
        }
    }

    private void handleChangeHeaderId() {
        try {
            GCToCS.AskChangeheaderId msg = GCToCS.AskChangeheaderId.parseFrom(otherMsg);
            userStatusService.handleChangeHeaderId(nsid, msg, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskChangeheaderId message", e);
        }
    }
}
