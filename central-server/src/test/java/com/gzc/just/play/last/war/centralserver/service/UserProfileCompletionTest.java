package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.UserProfileConsts;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/** 登录创角补全链路回归（对齐 C++ CSUserMgr_GCMsg.cpp 与 CSUser_MsgPoster.cpp）。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("登录创角：补全信息 / 改名 / 改头像")
class UserProfileCompletionTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private static final int MSG_ID_ORDER_POST_TO_GC = 24581;

    @Mock
    private StatusRepository statusRepository;

    @Mock
    private StatusCache statusCache;

    @Mock
    private AsyncPersistenceManager asyncPersistenceManager;

    @Mock
    private ChannelHandlerContext gateCtx;

    @Mock
    private Channel channel;

    private AiRobotNameCfgManager aiRobotNameCfgManager;

    private CsUserCfgManager csUserCfgManager;

    private User user;

    private MockedStatic<NetUtils> netUtils;

    @BeforeEach
    void setUp() {
        netUtils = Mockito.mockStatic(NetUtils.class);
        when(gateCtx.channel()).thenReturn(channel);
        aiRobotNameCfgManager = new AiRobotNameCfgManager();
        aiRobotNameCfgManager.init();
        csUserCfgManager = new CsUserCfgManager();
        csUserCfgManager.init();
        user = new User();
        user.setUserId(USER_ID);
        user.setUsername("alice");
        user.setGems(100L);
        user.setHeadId(1);
        user.setGender(1);
        user.setLevel(1);
        when(statusCache.get(USER_ID)).thenReturn(Optional.of(user));
        when(statusRepository.findAllNicknames()).thenReturn(List.of("已存在昵称"));
    }

    @AfterEach
    void tearDown() {
        netUtils.close();
    }

    private UserStatusService service() {
        UserStatusService service = new UserStatusService(statusRepository, statusCache,
            asyncPersistenceManager, aiRobotNameCfgManager, csUserCfgManager);
        service.init();
        service.bindUserSession(NSID, USER_ID);
        return service;
    }

    @Test
    @DisplayName("新用户登录 SHALL 下发空昵称，触发创角界面")
    void newUserTriggersProfileInput() throws Exception {
        when(statusRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(statusRepository.save(any())).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setUserId(USER_ID);
            return saved;
        });
        when(statusCache.get(anyLong())).thenAnswer(inv -> Optional.of(user));

        service().handleUserLogin(NSID,
            GCToCS.Login.newBuilder().setName("alice").build(), gateCtx);

        GSToGC.UserBaseInfo baseInfo = firstMessage(2, GSToGC.UserBaseInfo::parseFrom);
        assertEquals("", baseInfo.getNickname(), "空昵称 SHALL 触发 eGameEvent_InputUserData");
        assertEquals(USER_ID, baseInfo.getGuid());
    }

    @Test
    @DisplayName("补全信息 SHALL 按 C++ 顺序逐项校验并回真实错误码")
    void completeInfoValidationChain() throws Exception {
        assertCompleteRejected("", UserProfileConsts.E_NICK_NAME_NOT_ALLOWED);
        assertCompleteRepeatedName("a".repeat(33), UserProfileConsts.E_NICK_NAME_NOT_ALLOWED);
        assertCompleteRepeatedName("银".repeat(11), UserProfileConsts.E_NICK_NAME_NOT_ALLOWED,
            "11 个中文字 = 33 UTF-8 字节，SHALL 超 32 字节上限");
        assertCompleteRepeatedName("含,逗号", UserProfileConsts.E_NICK_NAME_NOT_ALLOWED);
        assertCompleteRepeatedName("银狼守护者", UserProfileConsts.E_NICK_NAME_COLLISION);
        assertCompleteRepeatedName("已存在昵称", UserProfileConsts.E_NICK_NAME_COLLISION);
    }

    @Test
    @DisplayName("补全成功 SHALL 写性别头像昵称、维护唯一集并重下发 UserBaseInfo")
    void completeInfoSuccess() throws Exception {
        UserStatusService service = service();
        service.handleCompleteUserInfo(NSID, completeInfo("新昵称", 7, 2), gateCtx);

        assertEquals("新昵称", user.getNickname());
        assertEquals(7, user.getHeadId());
        assertEquals(2, user.getGender());
        assertEquals(UserProfileConsts.E_NORMAL, askRetCode(8195));
        assertEquals("新昵称", firstMessage(2, GSToGC.UserBaseInfo::parseFrom).getNickname());
        service.handleCompleteUserInfo(NSID, completeInfo("新昵称", 7, 2), gateCtx);
        assertEquals(UserProfileConsts.E_NICK_NAME_COLLISION, lastAskRetCode(8195));
    }

    @Test
    @DisplayName("改名 SHALL 判定长度/冲突/钻石并扣钻、下发 NotifyNewNickname")
    void changeNickName() throws Exception {
        UserStatusService service = service();
        service.handleChangeNickName(NSID, GCToCS.ChangeNickName.newBuilder()
            .setNewnickname("ab").build(), gateCtx);
        assertEquals(UserProfileConsts.E_NICK_NAME_TOO_SHORT, lastAskRetCode(8286));

        user.setGems(10L);
        service.handleChangeNickName(NSID, GCToCS.ChangeNickName.newBuilder()
            .setNewnickname("全新昵称").build(), gateCtx);
        assertEquals(UserProfileConsts.E_DIAMOND_NOT_ENOUGH, lastAskRetCode(8286));
        assertEquals(10L, user.getGems(), "失败路径 SHALL NOT 扣钻");

        user.setGems(100L);
        service.handleChangeNickName(NSID, GCToCS.ChangeNickName.newBuilder()
            .setNewnickname("全新昵称").build(), gateCtx);
        assertEquals(80L, user.getGems());
        assertEquals("全新昵称", user.getNickname());
        assertEquals(UserProfileConsts.E_NORMAL, lastAskRetCode(8286));
        assertEquals("全新昵称",
            firstMessage(229, GSToGC.NotifyNewNickname::parseFrom).getNewnickname());
        assertEquals(80L, firstMessage(123, GSToGC.NotifyCurDiamond::parseFrom).getDiamond());
    }

    @Test
    @DisplayName("改头像 SHALL 下发 NotifyNewHeaderid 并落库")
    void changeHeaderId() throws Exception {
        service().handleChangeHeaderId(NSID, GCToCS.AskChangeheaderId.newBuilder()
            .setNewheaderid(16).build(), gateCtx);
        assertEquals(16, user.getHeadId());
        assertEquals(16,
            firstMessage(231, GSToGC.NotifyNewHeaderid::parseFrom).getNewheaderid());
    }

    @Test
    @DisplayName("真红：8286/8500 路由在位且 SHALL NOT 回退到 username 兜底昵称")
    void routingAndNoFallbackSourceLock() throws Exception {
        String forwarder = readSource("gate-server/src/main/java/com/gzc/just/play/last/war/"
            + "gateserver/handler/CentralMessageForwarder.java");
        assertTrue(forwarder.contains("8286,"));
        assertTrue(forwarder.contains("8500,"));
        String handler = readSource("central-server/src/main/java/com/gzc/just/play/last/war/"
            + "centralserver/handler/ReportGCMsgHandler.java");
        assertTrue(handler.contains("MSG_ID_CHANGE_NICK_NAME"));
        assertTrue(handler.contains("MSG_ID_CHANGE_HEADER_ID"));
        String service = readSource("central-server/src/main/java/com/gzc/just/play/last/war/"
            + "centralserver/service/UserStatusService.java");
        assertFalse(service.contains("user.getNickname() : user.getUsername()"));
        assertFalse(service.contains("\"Nick_\" + name"));
        assertTrue(service.contains("validateCompleteInfo(nickname)"));
    }

    private static String readSource(String relative) throws Exception {
        java.nio.file.Path current = java.nio.file.Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (java.nio.file.Files.isRegularFile(current.resolve("common/pom.xml"))) {
                return java.nio.file.Files.readString(current.resolve(relative));
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }

    private void assertCompleteRejected(String nickname, int expected) throws Exception {
        service().handleCompleteUserInfo(NSID, completeInfo(nickname, 1, 1), gateCtx);
        assertEquals(expected, lastAskRetCode(8195));
        netUtils.reset();
    }

    private void assertCompleteRepeatedName(String nickname, int expected) throws Exception {
        assertCompleteRejected(nickname, expected);
    }

    private void assertCompleteRepeatedName(String nickname, int expected, String message)
        throws Exception {
        service().handleCompleteUserInfo(NSID, completeInfo(nickname, 1, 1), gateCtx);
        assertEquals(expected, lastAskRetCode(8195), message);
        netUtils.reset();
    }

    private static GCToCS.CompleteInfo completeInfo(String nickname, int headId, int sex) {
        return GCToCS.CompleteInfo.newBuilder()
            .setNickname(nickname)
            .setHeadid(headId)
            .setSex(sex)
            .build();
    }

    private int askRetCode(int askId) throws Exception {
        int result = UserProfileConsts.E_NORMAL;
        for (CSToGS.OrderPostToGC order : sentOrders()) {
            if (order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE) {
                GSToGC.AskRet ret = GSToGC.AskRet.parseFrom(order.getOthermsg());
                if (ret.getAskid() == askId) {
                    result = ret.getErrorcode();
                }
            }
        }
        return result;
    }

    private int lastAskRetCode(int askId) throws Exception {
        return askRetCode(askId);
    }

    private <T> T firstMessage(int otherMsgId, ProtoParser<T> parser) throws Exception {
        for (CSToGS.OrderPostToGC order : sentOrders()) {
            if (order.getOthermsgid() == otherMsgId) {
                return parser.parse(order.getOthermsg());
            }
        }
        throw new AssertionError("missing message " + otherMsgId);
    }

    private List<CSToGS.OrderPostToGC> sentOrders() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(any(Channel.class), eq(MSG_ID_ORDER_POST_TO_GC),
            captor.capture()), atLeastOnce());
        List<CSToGS.OrderPostToGC> orders = new ArrayList<>();
        for (Object value : captor.getAllValues()) {
            if (value instanceof CSToGS.OrderPostToGC) {
                orders.add((CSToGS.OrderPostToGC) value);
            }
        }
        assertTrue(!orders.isEmpty(), "SHALL 有客户端下行消息");
        return orders;
    }

    @FunctionalInterface
    private interface ProtoParser<T> {
        T parse(com.google.protobuf.ByteString bytes) throws Exception;
    }
}
