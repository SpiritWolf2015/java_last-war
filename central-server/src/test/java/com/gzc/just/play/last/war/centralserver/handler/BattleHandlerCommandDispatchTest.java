package com.gzc.just.play.last.war.centralserver.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 三个 battle handler 的跨线程写入收口门禁：连接虚拟线程 SHALL 只投递命令，
 * 进程级状态写入 SHALL 在命令执行时才发生。
 */
@DisplayName("Battle handler：跨线程写入 SHALL 收口到 command")
class BattleHandlerCommandDispatchTest {

    /** 收集型命令通道：只记录不执行，用于在调用线程上验证「未就地写入」。 */
    private static final class RecordingSink implements DispatchCommandSink {

        private final List<Runnable> commands = new ArrayList<>();

        @Override
        public void accept(ThreadDispatchRoute route, Runnable command) {
            commands.add(command);
        }
    }

    @Test
    @DisplayName("FinishBattleHandler SHALL 投递 FinishBattleCommand，不在连接线程写 BattleManager")
    void finishBattleDispatchesCommand() throws Exception {
        BattleManager battleManager = mock(BattleManager.class);
        RecordingSink sink = new RecordingSink();
        FinishBattleHandler handler = new FinishBattleHandler();
        handler.configure(battleManager, sink);

        SSToCS.FinishBattle msg = SSToCS.FinishBattle.newBuilder()
            .setBattleid(77L)
            .setWinGrpID(1)
            .build();
        handler.handle(msg, null);

        verifyNoInteractions(battleManager);
        assertEquals(1, sink.commands.size(), "shall dispatch exactly one command");
        assertInstanceOf(FinishBattleCommand.class, sink.commands.get(0));

        sink.commands.get(0).run();
        verify(battleManager).completeBattleFromSceneResult(msg);
    }

    @Test
    @DisplayName("CreateBattleResponseHandler 成功 SHALL 在 command 内 markPlayersInBattle")
    void createBattleSuccessRunsMarkPlayersInBattle() throws Exception {
        BattleManager battleManager = mock(BattleManager.class);
        RecordingSink sink = new RecordingSink();
        CreateBattleResponseHandler handler = new CreateBattleResponseHandler();
        handler.configure(battleManager, sink);

        SSToCS.CreateBattleResponse rsp = SSToCS.CreateBattleResponse.newBuilder()
            .setBattleid(88L)
            .setRst(true)
            .build();
        handler.handle(rsp, null);

        verifyNoInteractions(battleManager);
        assertEquals(1, sink.commands.size(), "shall dispatch exactly one command");
        assertInstanceOf(CreateBattleResponseCommand.class, sink.commands.get(0));

        sink.commands.get(0).run();
        verify(battleManager).markPlayersInBattle(88L);
    }

    @Test
    @DisplayName("CreateBattleResponseHandler 失败 SHALL 在 command 内回滚并销毁战斗")
    void createBattleFailureRunsRollbackAndDestroy() throws Exception {
        BattleManager battleManager = mock(BattleManager.class);
        RecordingSink sink = new RecordingSink();
        CreateBattleResponseHandler handler = new CreateBattleResponseHandler();
        handler.configure(battleManager, sink);

        SSToCS.CreateBattleResponse rsp = SSToCS.CreateBattleResponse.newBuilder()
            .setBattleid(99L)
            .setRst(false)
            .build();
        handler.handle(rsp, null);

        verifyNoInteractions(battleManager);
        assertEquals(1, sink.commands.size(), "shall dispatch exactly one command");

        sink.commands.get(0).run();
        verify(battleManager).rollbackPlayersToLobby(99L);
        verify(battleManager).destroyBattle(99L);
    }

    @Test
    @DisplayName("SyncAllBattleInfoHandler SHALL 投递 SyncAllBattleInfoCommand，不在连接线程 reconcile")
    void syncAllBattleInfoDispatchesCommand() throws Exception {
        BattleReconciliationService service = mock(BattleReconciliationService.class);
        RecordingSink sink = new RecordingSink();
        SyncAllBattleInfoHandler handler = new SyncAllBattleInfoHandler();
        handler.configure(service, sink);

        SSToCS.SyncAllBattleInfo msg = SSToCS.SyncAllBattleInfo.newBuilder()
            .addPlaybattle(7L)
            .setMaxbattleid(500L)
            .build();
        handler.handle(msg, null);

        verifyNoInteractions(service);
        assertEquals(1, sink.commands.size(), "shall dispatch exactly one command");
        assertInstanceOf(SyncAllBattleInfoCommand.class, sink.commands.get(0));

        sink.commands.get(0).run();
        verify(service).reconcile(List.of(7L), 500L, null);
    }
}
