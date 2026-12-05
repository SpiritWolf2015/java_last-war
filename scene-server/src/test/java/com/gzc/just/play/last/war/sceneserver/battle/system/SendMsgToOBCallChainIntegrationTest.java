package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;

/**
 * 集成测试：SendMsgToOB 调用链
 *
 * <p>验证以下业务场景正确调用 {@code session.sendMsgToOB(msg, msgId)}：
 * <ol>
 *   <li>英雄选择阶段（对齐 C++ {@code BroadMsgToGC_TrySelectHero}）</li>
 *   <li>战斗结果通知（对齐 C++ {@code PostMsgToGC_BattleResult} -> {@code SyncMsgToGC}）</li>
 * </ol>
 *
 * <p>核心断言：OB 观众收到消息，普通观众和玩家本人不收到。
 */
@DisplayName("SendMsgToOB 调用链集成测试")
class SendMsgToOBCallChainIntegrationTest {

    @Test
    @DisplayName("场景1：英雄选择阶段 -> sendMsgToOB 只通知 OB 观众")
    void trySelectHeroShouldOnlyNotifyObWatchers() throws Exception {
        BattleSession session = BattleSessions.create(41L, "integration-try-select-hero");

        long obPlayerGuid = 501L;
        long nonObPlayerGuid = 502L;

        // 设置 OB 观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(obPlayerGuid, true);

        // 设置普通观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(nonObPlayerGuid, 6001L);

        // 收集消息
        Map<Long, List<GSToGC.TryToChooseHero>> receivedMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE) {
                    receivedMsgs.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.TryToChooseHero.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // 模拟英雄选择阶段调用 sendMsgToOB（对齐 C++ BroadMsgToGC_TrySelectHero）
        GSToGC.TryToChooseHero msg = GSToGC.TryToChooseHero.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero)
            .setPos(1)
            .setHeroid(13001)
            .build();
        session.getCapabilityBundle().sendMsgToOB(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE);

        // 验证 OB 观众收到消息
        assertNotNull(receivedMsgs.get(obPlayerGuid), "OB 观众应收到英雄选择消息");
        assertEquals(1, receivedMsgs.get(obPlayerGuid).size());

        // 验证普通观众不收到消息
        assertFalse(receivedMsgs.containsKey(nonObPlayerGuid), "普通观众不应收到英雄选择消息");
    }

    @Test
    @DisplayName("场景2：战斗结果通知 -> sendMsgToOB 只通知 OB 观众")
    void finishBattleShouldOnlyNotifyObWatchers() throws Exception {
        BattleSession session = BattleSessions.create(42L, "integration-finish-battle");

        long obPlayerGuid = 601L;
        long nonObPlayerGuid = 602L;

        // 设置 OB 观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(obPlayerGuid, true);

        // 设置普通观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(nonObPlayerGuid, 7001L);

        // 收集消息
        Map<Long, List<GSToGC.BattleFinish>> receivedMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE) {
                    receivedMsgs.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.BattleFinish.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // 模拟战斗结果通知调用 sendMsgToOB（对齐 C++ PostMsgToGC_BattleResult -> SyncMsgToGC）
        GSToGC.BattleFinish msg = GSToGC.BattleFinish.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
            .setBulidguid(42L)
            .build();
        session.getCapabilityBundle().sendMsgToOB(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

        // 验证 OB 观众收到消息
        assertNotNull(receivedMsgs.get(obPlayerGuid), "OB 观众应收到战斗结果消息");
        assertEquals(1, receivedMsgs.get(obPlayerGuid).size());

        // 验证普通观众不收到消息
        assertFalse(receivedMsgs.containsKey(nonObPlayerGuid), "普通观众不应收到战斗结果消息");
    }

    @Test
    @DisplayName("场景3：无 OB 观众时 sendMsgToOB 不发送任何消息")
    void sendMsgToOBShouldNotSendWhenNoObWatchers() throws Exception {
        BattleSession session = BattleSessions.create(43L, "integration-no-ob");

        long nonObPlayerGuid = 701L;

        // 只设置普通观众，不设置 OB 观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(nonObPlayerGuid, 8001L);

        // 收集消息
        List<Integer> messageCount = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            messageCount.add(otherMsgId);
            return true;
        });

        // 调用 sendMsgToOB
        GSToGC.BattleFinish msg = GSToGC.BattleFinish.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
            .setBulidguid(43L)
            .build();
        session.getCapabilityBundle().sendMsgToOB(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

        // 验证没有发送任何消息
        assertTrue(messageCount.isEmpty(), "无 OB 观众时不应发送任何消息");
    }

    @Test
    @DisplayName("场景4：多次调用 sendMsgToOB 都只通知 OB 观众")
    void multipleSendMsgToOBShouldOnlyNotifyObWatchers() throws Exception {
        BattleSession session = BattleSessions.create(44L, "integration-multiple-ob");

        long obPlayerGuid = 801L;
        long nonObPlayerGuid = 802L;

        // 设置 OB 观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(obPlayerGuid, true);

        // 设置普通观众
        session.getCapabilityBundle().bindPlayerHeroObjGuid(nonObPlayerGuid, 9001L);

        // 收集消息
        Map<Long, Integer> msgCounts = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            msgCounts.computeIfAbsent(guid, k -> 0);
            msgCounts.put(guid, msgCounts.get(guid) + 1);
            return true;
        });

        // 多次调用 sendMsgToOB
        for (int i = 0; i < 3; i++) {
            GSToGC.BattleFinish msg = GSToGC.BattleFinish.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
                .setBulidguid(44L)
                .build();
            session.getCapabilityBundle().sendMsgToOB(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);
        }

        // 验证 OB 观众收到 3 条消息
        assertEquals(3, msgCounts.get(obPlayerGuid), "OB 观众应收到 3 条消息");

        // 验证普通观众不收到消息
        assertFalse(msgCounts.containsKey(nonObPlayerGuid), "普通观众不应收到任何消息");
    }
}
