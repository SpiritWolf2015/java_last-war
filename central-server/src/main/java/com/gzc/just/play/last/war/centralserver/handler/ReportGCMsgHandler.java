package com.gzc.just.play.last.war.centralserver.handler;

import javax.inject.Inject;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;
import com.gzc.just.play.last.war.centralserver.service.GuideLoginService;
import com.gzc.just.play.last.war.centralserver.service.GuideStepCompService;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

@MessageHandler(name = "CentralReportGCMsgHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.GS)
public class ReportGCMsgHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportGCMsgHandler.class);

    private static final int MSG_ID_ASK_LOGIN = 8193;

    private static final int MSG_ID_COMPLETE_INFO = 8195;

    private static final int MSG_ID_CHANGE_NICK_NAME = 8286;

    private static final int MSG_ID_CHANGE_HEADER_ID = 8500;

    private static final int MSG_ID_CREATE_MATCH_TEAM = 8280;

    private static final int MSG_ID_START_MATCH = 8284;

    private static final int MSG_ID_STOP_MATCH = 8285;

    private static final int MSG_ID_REQUEST_MATCH_TEAM_LIST = 8287;

    private static final int MSG_ID_ASK_GUIDE_BATTLE = 8240;

    private static final int MSG_ID_COMP_CS_GUIDE_STEP = 8242;

    @Inject
    UserStatusService userStatusService;

    @Inject
    MatchmakingService matchmakingService;

    private GuideBattleCreationService guideBattleCreationService;

    private GuideLoginService guideLoginService;

    private GuideStepCompService guideStepCompService;

    private DispatchCommandSink commandSink;

    /**
     * 显式注入业务依赖，替代容器对字段的隐式注入。
     *
     * @param userStatusService 用户状态服务
     * @param matchmakingService 匹配服务
     */
    public void configure(UserStatusService userStatusService, MatchmakingService matchmakingService) {
        this.userStatusService = userStatusService;
        this.matchmakingService = matchmakingService;
    }

    /**
     * 注入登录期教学进度服务，由图初始化后显式调用。
     *
     * @param guideLoginService 登录期教学进度服务
     */
    public void configureGuideLogin(GuideLoginService guideLoginService) {
        this.guideLoginService = guideLoginService;
    }

    /**
     * 注入引导步骤完成服务，由图初始化后显式调用（命令通道复用 configureGuideBattle 注入的 commandSink）。
     *
     * @param guideStepCompService 引导步骤完成服务
     */
    public void configureGuideStepComp(GuideStepCompService guideStepCompService) {
        this.guideStepCompService = guideStepCompService;
    }

    /**
     * 注入引导战建战服务与全局 actor 命令通道，由图初始化后显式调用。
     *
     * <p>引导战请求 SHALL 只做反序列化与身份解析，建战封装成 {@link GuideBattleCommand}
     * 投递全局 actor；SHALL NOT 在连接虚拟线程直接取号或写战斗状态。</p>
     *
     * <p>{@code commandSink} 是入口的通用命令通道：除引导战 8240 外，8280 / 8284 / 8285 /
     * 8287 四个匹配分支 SHALL 同样经具名命令投递，匹配态写入 SHALL 只在全局 actor 线程发生。</p>
     *
     * @param guideBattleCreationService 引导战建战服务
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configureGuideBattle(GuideBattleCreationService guideBattleCreationService,
        DispatchCommandSink commandSink) {
        this.guideBattleCreationService = guideBattleCreationService;
        this.commandSink = commandSink;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToCS.ReportGCMsg reportMsg = null;
        if (message instanceof byte[]) {
            reportMsg = GSToCS.ReportGCMsg.parseFrom((byte[]) message);
        } else if (message instanceof GSToCS.ReportGCMsg) {
            reportMsg = (GSToCS.ReportGCMsg) message;
        }

        if (reportMsg == null) {
            LOGGER.error("Failed to parse ReportGCMsg");
            return;
        }

        int nsid = reportMsg.getNsid();
        int otherMsgId = reportMsg.getOthermsgid();
        ByteString otherMsg = reportMsg.getOthermsg();

        if (otherMsgId == MSG_ID_ASK_LOGIN) {
            handleAskLogin(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_COMPLETE_INFO) {
            handleCompleteInfo(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_CHANGE_NICK_NAME) {
            handleChangeNickName(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_CHANGE_HEADER_ID) {
            handleChangeHeaderId(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_CREATE_MATCH_TEAM) {
            handleCreateMatchTeam(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_START_MATCH) {
            handleStartMatch(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_STOP_MATCH) {
            handleStopMatch(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_REQUEST_MATCH_TEAM_LIST) {
            handleRequestMatchTeamList(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_ASK_GUIDE_BATTLE) {
            handleAskGuideBattle(nsid, otherMsg, ctx);
        } else if (otherMsgId == MSG_ID_COMP_CS_GUIDE_STEP) {
            handleCompCSGuideStep(nsid, otherMsg, ctx);
        } else {
            LOGGER.debug("Received forwarded message {} from Gate for nsid {}", otherMsgId, nsid);
        }
    }

    private void handleAskLogin(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.Login login = GCToCS.Login.parseFrom(otherMsg);
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new GuideLoginCommand(guideLoginService, userStatusService, login, nsid, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse inner Login message", e);
        }
    }

    private void handleCompleteInfo(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UserStatusCommand(userStatusService, MSG_ID_COMPLETE_INFO, nsid, otherMsg, ctx));
    }

    private void handleChangeNickName(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UserStatusCommand(userStatusService, MSG_ID_CHANGE_NICK_NAME, nsid, otherMsg, ctx));
    }

    private void handleChangeHeaderId(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UserStatusCommand(userStatusService, MSG_ID_CHANGE_HEADER_ID, nsid, otherMsg, ctx));
    }

    private void handleCreateMatchTeam(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskCreateMatchTeam createMatch = GCToCS.AskCreateMatchTeam.parseFrom(otherMsg);
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new CreateMatchTeamCommand(matchmakingService, nsid, createMatch, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskCreateMatchTeam message", e);
        }
    }

    private void handleStartMatch(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskStartMatch startMatch = GCToCS.AskStartMatch.parseFrom(otherMsg);
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new StartMatchCommand(matchmakingService, nsid, startMatch, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskStartMatch message", e);
        }
    }

    private void handleStopMatch(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskStopMatch stopMatch = GCToCS.AskStopMatch.parseFrom(otherMsg);
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new StopMatchCommand(matchmakingService, nsid, stopMatch, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskStopMatch message", e);
        }
    }

    private void handleRequestMatchTeamList(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.RequestMatchTeamList request = GCToCS.RequestMatchTeamList.parseFrom(otherMsg);
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new RequestMatchTeamListCommand(matchmakingService, nsid, request, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse RequestMatchTeamList message", e);
        }
    }

    /**
     * 处理引导步骤完成请求（GC 8242，经 ReportGCMsg.othermsgid 转发到本入口）。
     *
     * <p>SHALL 只做反序列化、身份解析与命令投递；进度追加与失败回包 SHALL 全部在
     * {@link GuideStepCompCommand} 内完成。</p>
     */
    private void handleCompCSGuideStep(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.GuideCSStepComp msg = GCToCS.GuideCSStepComp.parseFrom(otherMsg);
            if (guideStepCompService == null || commandSink == null) {
                LOGGER.error("Guide step comp not wired, drop request for nsid {}", nsid);
                return;
            }
            boolean bcomp = msg.hasBcomp() && msg.getBcomp();
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new GuideStepCompCommand(guideStepCompService, userStatusService,
                nsid, msg.getGuidepart(), bcomp, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse GuideCSStepComp message", e);
        }
    }

    /**
     * 处理引导战建战请求（GC 8240，经 ReportGCMsg.othermsgid 转发到本入口）。
     *
     * <p>SHALL 只做反序列化、身份解析与命令投递；校验、发号、战斗状态写入与
     * {@code CreateBattle} 下发 SHALL 全部在 {@link GuideBattleCommand} 内完成。</p>
     */
    private void handleAskGuideBattle(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskCSCreateGuideBattle msg = GCToCS.AskCSCreateGuideBattle.parseFrom(otherMsg);
            if (guideBattleCreationService == null || commandSink == null) {
                LOGGER.error("Guide battle entry not wired, drop ask guide battle for nsid {}", nsid);
                return;
            }
            int ntype = msg.hasNtype() ? msg.getNtype().getNumber() : 0;
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new GuideBattleCommand(guideBattleCreationService, userStatusService,
                nsid, msg.getMapid(), ntype, ctx));
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskCSCreateGuideBattle message", e);
        }
    }

    @Override
    public int getMessageId() {
        return 8195; // eMsgToCSFromGS_ReportGCMsg
    }

    @Override
    public String getName() {
        return "ReportGCMsgHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
