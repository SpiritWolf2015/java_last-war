package com.gzc.just.play.last.war.centralserver.handler;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.lang.reflect.Field;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGCMsgHandler：四个匹配分支 SHALL 经具名命令投递（S4）")
class ReportGCMsgHandlerMatchTeamListTest {

    @Mock
    private MatchmakingService matchmakingService;

    @Mock
    private DispatchCommandSink commandSink;

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }

    private Runnable dispatch(int otherMsgId, ByteString body) throws Exception {
        ReportGCMsgHandler handler = new ReportGCMsgHandler();
        inject(handler, "matchmakingService", matchmakingService);
        inject(handler, "commandSink", commandSink);

        GSToCS.ReportGCMsg envelope = GSToCS.ReportGCMsg.newBuilder()
            .setMsgid(GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg)
            .setNsid(77)
            .setOthermsgid(otherMsgId)
            .setOthermsg(body)
            .build();
        handler.handle(envelope, null);

        ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
        verify(commandSink).accept(any(), captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("S4-8280 创建匹配队伍 SHALL 投递 CreateMatchTeamCommand，不在连接线程写匹配态")
    void dispatchesCreateMatchTeam() throws Exception {
        Runnable cmd = dispatch(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskCreateMatchTeam_VALUE,
            GCToCS.AskCreateMatchTeam.getDefaultInstance().toByteString());
        verifyNoInteractions(matchmakingService);
        assertInstanceOf(CreateMatchTeamCommand.class, cmd);
        cmd.run();
        verify(matchmakingService).handleCreateMatchTeam(eq(77),
            any(GCToCS.AskCreateMatchTeam.class), isNull());
    }

    @Test
    @DisplayName("S4-8284 开始匹配 SHALL 投递 StartMatchCommand，不在连接线程写匹配态")
    void dispatchesStartMatch() throws Exception {
        Runnable cmd = dispatch(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStartMatch_VALUE,
            GCToCS.AskStartMatch.getDefaultInstance().toByteString());
        verifyNoInteractions(matchmakingService);
        assertInstanceOf(StartMatchCommand.class, cmd);
        cmd.run();
        verify(matchmakingService).handleStartMatch(eq(77),
            any(GCToCS.AskStartMatch.class), isNull());
    }

    @Test
    @DisplayName("S4-8285 停止匹配 SHALL 投递 StopMatchCommand，不在连接线程写匹配态")
    void dispatchesStopMatch() throws Exception {
        Runnable cmd = dispatch(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStopMatch_VALUE,
            GCToCS.AskStopMatch.getDefaultInstance().toByteString());
        verifyNoInteractions(matchmakingService);
        assertInstanceOf(StopMatchCommand.class, cmd);
        cmd.run();
        verify(matchmakingService).handleStopMatch(eq(77),
            any(GCToCS.AskStopMatch.class), isNull());
    }

    @Test
    @DisplayName("S4-8287 请求匹配队伍列表 SHALL 投递 RequestMatchTeamListCommand，不在连接线程写匹配态")
    void dispatchesRequestMatchTeamList() throws Exception {
        Runnable cmd = dispatch(GCToCS.MsgNum.eMsgToGSToCSFromGC_RequestMatchTeamList_VALUE,
            GCToCS.RequestMatchTeamList.getDefaultInstance().toByteString());
        verifyNoInteractions(matchmakingService);
        assertInstanceOf(RequestMatchTeamListCommand.class, cmd);
        cmd.run();
        verify(matchmakingService).handleRequestMatchTeamList(eq(77),
            any(GCToCS.RequestMatchTeamList.class), isNull());
    }
}
