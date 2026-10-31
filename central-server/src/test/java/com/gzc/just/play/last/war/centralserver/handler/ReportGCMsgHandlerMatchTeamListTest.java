package com.gzc.just.play.last.war.centralserver.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGCMsgHandler：8287 分发")
class ReportGCMsgHandlerMatchTeamListTest {

    @Mock
    private MatchmakingService matchmakingService;

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("othermsgid=8287 SHALL 分发到 MatchmakingService.handleRequestMatchTeamList")
    void forwardsRequestMatchTeamList() throws Exception {
        ReportGCMsgHandler handler = new ReportGCMsgHandler();
        inject(handler, "matchmakingService", matchmakingService);

        GSToCS.ReportGCMsg envelope = GSToCS.ReportGCMsg.newBuilder()
                .setMsgid(GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg)
                .setNsid(77)
                .setOthermsgid(GCToCS.MsgNum.eMsgToGSToCSFromGC_RequestMatchTeamList_VALUE)
                .setOthermsg(GCToCS.RequestMatchTeamList.getDefaultInstance().toByteString())
                .build();

        handler.handle(envelope, null);

        verify(matchmakingService).handleRequestMatchTeamList(eq(77),
                any(GCToCS.RequestMatchTeamList.class), isNull());
    }
}
