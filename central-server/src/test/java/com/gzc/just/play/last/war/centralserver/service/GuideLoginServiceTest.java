package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 登录期教学进度服务回归（Scenario S4 / S5 / S6 / S9 / S10）。
 *
 * <p>{@code NetUtils.sendMsg} 用 {@link MockedStatic} 拦截并捕获
 * {@code CSToGS.OrderPostToGC}，解析内层 protobuf 校验 300 / 8193 的下发形态。</p>
 */
@DisplayName("GuideLoginService：进度下发与顶号保护（S4/S5/S6/S9/S10）")
class GuideLoginServiceTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private GuideStepDao guideStepDao;

    private DevUnlockCfgManager devUnlockCfgManager;

    private UserStatusService userStatusService;

    private ChannelHandlerContext gateCtx;

    private Channel channel;

    private GuideLoginService service;

    private MockedStatic<NetUtils> netUtils;

    @BeforeEach
    void setUp() {
        guideStepDao = mock(GuideStepDao.class);
        devUnlockCfgManager = mock(DevUnlockCfgManager.class);
        userStatusService = mock(UserStatusService.class);
        gateCtx = mock(ChannelHandlerContext.class);
        channel = mock(Channel.class);
        netUtils = Mockito.mockStatic(NetUtils.class);
        when(gateCtx.channel()).thenReturn(channel);
        service = new GuideLoginService();
        service.configure(guideStepDao, devUnlockCfgManager, userStatusService);
    }

    @AfterEach
    void tearDown() {
        netUtils.close();
    }

    @Test
    @DisplayName("S4 跳过开发开关 SHALL 下发 allcomp=true")
    void s4_skipGuideShallSendAllComp() throws Exception {
        when(devUnlockCfgManager.isSkipGuide()).thenReturn(true);

        service.postCurrentGuideSteps(USER_ID, NSID, gateCtx);

        GSToGC.GuideCSStepInfo info = captureGuideStepInfo();
        assertTrue(info.getAllcomp(), "跳过开发开关 SHALL 下发 allcomp=true");
        assertTrue(info.getTaskidList().isEmpty(), "allcomp=true 时 taskid SHALL 为空");
        verify(guideStepDao).loadSteps(USER_ID);
    }

    @Test
    @DisplayName("S4 已完成引导 SHALL 下发 allcomp=true")
    void s4_guideEndShallSendAllComp() throws Exception {
        when(devUnlockCfgManager.isSkipGuide()).thenReturn(false);
        when(guideStepDao.isGuideEnd(USER_ID)).thenReturn(true);

        service.postCurrentGuideSteps(USER_ID, NSID, gateCtx);

        assertTrue(captureGuideStepInfo().getAllcomp(), "含 ok 时 SHALL 下发 allcomp=true");
        verify(guideStepDao, never()).completedTaskIds(anyLong());
    }

    @Test
    @DisplayName("S5 未完成 SHALL 下发 taskid 列表")
    void s5_unfinishedShallSendTaskIds() throws Exception {
        when(devUnlockCfgManager.isSkipGuide()).thenReturn(false);
        when(guideStepDao.isGuideEnd(USER_ID)).thenReturn(false);
        when(guideStepDao.completedTaskIds(USER_ID)).thenReturn(List.of(1001, 1002));

        service.postCurrentGuideSteps(USER_ID, NSID, gateCtx);

        GSToGC.GuideCSStepInfo info = captureGuideStepInfo();
        assertFalse(info.getAllcomp());
        assertEquals(List.of(1001, 1002), info.getTaskidList());
    }

    @Test
    @DisplayName("S6 开发跳过分支 SHALL NOT 改状态或落库")
    void s6_skipGuideShallNotChangeOrFlushSteps() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_COUNT_GUIDE_ROW), eq(Long.class), anyLong()))
            .thenReturn(1L);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), anyLong()))
            .thenReturn("");
        GuideStepDao realDao = new GuideStepDao();
        realDao.configure(jdbc);
        when(devUnlockCfgManager.isSkipGuide()).thenReturn(true);
        service.configure(realDao, devUnlockCfgManager, userStatusService);

        service.postCurrentGuideSteps(USER_ID, NSID, gateCtx);

        assertTrue(captureGuideStepInfo().getAllcomp());
        assertTrue(realDao.completedTaskIds(USER_ID).isEmpty(), "进度串 SHALL 保持为空");
        assertFalse(realDao.isGuideEnd(USER_ID));
        verify(jdbc, never()).update(
            eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), any(), any());
    }

    @Test
    @DisplayName("S9 Guide1 中 SHALL 拒绝顶号并回 AskRet(8193)")
    void s9_guide1ShallRejectRelogin() throws Exception {
        when(userStatusService.resolveUserIdByName("tester")).thenReturn(USER_ID);
        User user = userInBattle(123L, BattleType.Guide1);
        when(userStatusService.getUserInfoObject(USER_ID)).thenReturn(user);

        boolean rejected = service.rejectGuideBattleRelogin("tester", NSID, gateCtx);

        assertTrue(rejected);
        GSToGC.AskRet askRet = captureAskRet();
        assertEquals(GuideProgressConsts.ASK_ID_LOGIN, askRet.getAskid());
        assertEquals(GuideProgressConsts.ERR_GUIDE_USER_FORBIT, askRet.getErrorcode());
    }

    @Test
    @DisplayName("S10 其它状态 SHALL 放行")
    void s10_otherStatesShallPass() {
        when(userStatusService.resolveUserIdByName("tester")).thenReturn(USER_ID);
        when(userStatusService.getUserInfoObject(USER_ID))
            .thenReturn(userInBattle(0L, BattleType.Guide1));
        assertFalse(service.rejectGuideBattleRelogin("tester", NSID, gateCtx));

        when(userStatusService.getUserInfoObject(USER_ID))
            .thenReturn(userInBattle(123L, BattleType.Guide2));
        assertFalse(service.rejectGuideBattleRelogin("tester", NSID, gateCtx));

        when(userStatusService.getUserInfoObject(USER_ID))
            .thenReturn(userInBattle(123L, BattleType.Match));
        assertFalse(service.rejectGuideBattleRelogin("tester", NSID, gateCtx));

        when(userStatusService.resolveUserIdByName("newbie")).thenReturn(null);
        assertFalse(service.rejectGuideBattleRelogin("newbie", NSID, gateCtx));

        netUtils.verifyNoInteractions();
    }

    private User userInBattle(long battleId, BattleType type) {
        User user = new User();
        user.getBattleInfo().changeTypeWithState(type);
        user.getBattleInfo().changeBattleId(battleId);
        return user;
    }

    private GSToGC.GuideCSStepInfo captureGuideStepInfo() throws Exception {
        CSToGS.OrderPostToGC order = captureOrder();
        assertEquals(GuideProgressConsts.MSG_ID_GUIDE_RESP, order.getOthermsgid());
        return GSToGC.GuideCSStepInfo.parseFrom(order.getOthermsg());
    }

    private GSToGC.AskRet captureAskRet() throws Exception {
        CSToGS.OrderPostToGC order = captureOrder();
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE, order.getOthermsgid());
        return GSToGC.AskRet.parseFrom(order.getOthermsg());
    }

    private CSToGS.OrderPostToGC captureOrder() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(eq(channel),
            eq(GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC), captor.capture()));
        return (CSToGS.OrderPostToGC) captor.getValue();
    }
}
