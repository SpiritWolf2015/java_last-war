package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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

import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 引导步骤完成服务回归（Scenario S14 / S15 / S16）。
 *
 * <p>用真实 {@link GuideStepDao} + mock {@code JdbcTemplate} 验证标脏语义，
 * 用 {@link MockedStatic} 捕获 8240 askid 的 AskRet 下发。</p>
 */
@DisplayName("GuideStepCompService：追加 / 去重回包 / 不立即落库（S14/S15/S16）")
class GuideStepCompServiceTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private JdbcTemplate jdbc;

    private GuideStepDao dao;

    private GuideStepCompService service;

    private ChannelHandlerContext gateCtx;

    private Channel channel;

    private MockedStatic<NetUtils> netUtils;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_COUNT_GUIDE_ROW), eq(Long.class), anyLong()))
            .thenReturn(1L);
        dao = new GuideStepDao();
        dao.configure(jdbc);
        service = new GuideStepCompService();
        service.configure(dao);
        gateCtx = mock(ChannelHandlerContext.class);
        channel = mock(Channel.class);
        when(gateCtx.channel()).thenReturn(channel);
        netUtils = Mockito.mockStatic(NetUtils.class);
    }

    @AfterEach
    void tearDown() {
        netUtils.close();
    }

    @Test
    @DisplayName("S14 首次完成 SHALL 追加并标脏")
    void s14_firstCompletionShallAppendAndMarkDirty() throws Exception {
        loadSteps("");
        service.completeStep(USER_ID, NSID, 1001, false, gateCtx);
        assertEquals(List.of(1001), dao.completedTaskIds(USER_ID));
        service.completeStep(USER_ID, NSID, 1002, true, gateCtx);
        assertEquals(List.of(1001, 1002), dao.completedTaskIds(USER_ID));
        assertTrue(dao.isGuideEnd(USER_ID));
        netUtils.verifyNoInteractions();
    }

    @Test
    @DisplayName("S15 重复或已结束 SHALL 拒绝并回 AskRet(8240)")
    void s15_duplicateOrEndedShallReplyAskRet8240() throws Exception {
        loadSteps(",1001");
        service.completeStep(USER_ID, NSID, 1001, false, gateCtx);
        assertEquals(GuideProgressConsts.ASK_ID_GUIDE_BATTLE, captureAskRet().getAskid());
        assertEquals(List.of(1001), dao.completedTaskIds(USER_ID));
        netUtils.reset();

        loadSteps(",1001,1002,ok");
        service.completeStep(USER_ID, NSID, 1004, false, gateCtx);
        assertEquals(GuideProgressConsts.ERR_EXIST_GUIDE_TASK_ID, captureAskRet().getErrorcode());
        assertEquals(List.of(1001, 1002), dao.completedTaskIds(USER_ID));
    }

    @Test
    @DisplayName("S16 失败路径零写回、成功路径只标脏")
    void s16_failedShallNotFlushAndSuccessShallOnlyMarkDirty() throws Exception {
        loadSteps(",1001");
        service.completeStep(USER_ID, NSID, 1001, false, gateCtx);
        org.mockito.Mockito.verify(jdbc, never()).update(
            eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), any(), any());

        service.completeStep(USER_ID, NSID, 1002, false, gateCtx);
        assertEquals(List.of(1001, 1002), dao.completedTaskIds(USER_ID), "成功 SHALL 标脏进度串");
        org.mockito.Mockito.verify(jdbc, never()).update(
            eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), any(), any());

        dao.flushChanged(USER_ID);
        org.mockito.Mockito.verify(jdbc).update(
            eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), eq(",1001,1002"), eq(USER_ID));
    }

    private void loadSteps(String saved) {
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), anyLong()))
            .thenReturn(saved);
        dao.loadSteps(USER_ID);
    }

    private GSToGC.AskRet captureAskRet() throws Exception {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(eq(channel),
            eq(GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC), captor.capture()));
        CSToGS.OrderPostToGC order = (CSToGS.OrderPostToGC) captor.getValue();
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE, order.getOthermsgid());
        return GSToGC.AskRet.parseFrom(order.getOthermsg());
    }
}
