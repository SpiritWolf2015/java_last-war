package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/** 开局英雄信息广播与击杀/死亡战绩同步的门禁。 */
@DisplayName("开局英雄信息广播与战绩同步验收")
class BattleHeroInfoBroadcastTest {

    private BattleSession session;
    private List<GSToGC.HeroKills> heroKillsMessages;
    private List<GSToGC.CurDeadTimes> curDeadTimesMessages;
    private BattleNotifyService notifyService;

    @BeforeEach
    void setUp() {
        session = BattleSessions.create(777L, "hero-info-broadcast");
        heroKillsMessages = new ArrayList<>();
        curDeadTimesMessages = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, msgId) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroKills_VALUE
                && msg instanceof GSToGC.HeroKills heroKills) {
                heroKillsMessages.add(heroKills);
            }
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyCurDeadTimes_VALUE
                && msg instanceof GSToGC.CurDeadTimes curDeadTimes) {
                curDeadTimesMessages.add(curDeadTimes);
            }
        });
        notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
            session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                        session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                            new NpcService(new BattlePojoQueryDao(),
                        new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO));
    }

    @Test
    @DisplayName("notifyHeroKills：组 HeroKills(47) 并走 BroadMsgToGC")
    void notifyHeroKillsShouldBroadcastHeroKills() {
        notifyService.notifyHeroKills(113L, 3);

        assertEquals(1, heroKillsMessages.size(), "击杀英雄 SHALL 广播一次 HeroKills(47)");
        GSToGC.HeroKills msg = heroKillsMessages.get(0);
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroKills, msg.getMsgid());
        assertEquals(113L, msg.getGuid());
        assertEquals(3, msg.getKills());
    }

    @Test
    @DisplayName("notifyCurDeadTimes：组 CurDeadTimes(48) 并走 BroadMsgToGC")
    void notifyCurDeadTimesShouldBroadcastDeadTimes() {
        notifyService.notifyCurDeadTimes(113L, 2, 2, 1, 209L);

        assertEquals(1, curDeadTimesMessages.size(), "英雄死亡 SHALL 广播一次 CurDeadTimes(48)");
        GSToGC.CurDeadTimes msg = curDeadTimesMessages.get(0);
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyCurDeadTimes, msg.getMsgid());
        assertEquals(113L, msg.getObjguid());
        assertEquals(2, msg.getDeadtimes());
        assertEquals(2, msg.getKillerCamp());
        assertEquals(1, msg.getCamp());
        assertEquals(209L, msg.getReasonheroguid());
    }

    @Test
    @DisplayName("broadcastOutlet：47/48 走 sendMsgToAllWatcher 而非 SendMsgToSelfAndOB")
    void killDeathProtocolsShouldUseAllWatcherOutlet() throws IOException {
        String source = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/system/BattleNotifyService.java");
        assertTrue(source.contains(
            "outbound.sendMsgToAllWatcher(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroKills_VALUE)"),
            "HeroKills SHALL 对齐 C++ BroadMsgToGC 广播");
        assertTrue(source.contains("outbound.sendMsgToAllWatcher(builder.build(), "
            + "GSToGC.MsgID.eMsgToGCFromGS_NotifyCurDeadTimes_VALUE)"),
            "CurDeadTimes SHALL 对齐 C++ BroadMsgToGC 广播");
    }

    @Test
    @DisplayName("bootstrapBroadcastsHeroInfo：建战入场收尾下发 BroadcastBattleHeroInfo(55)")
    void bootstrapShouldBroadcastBattleHeroInfo() throws IOException {
        String service = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "process/BattleService.java");
        assertTrue(service.contains("context.reconnectSnapshotService().broadcastBattleHeroInfoSnapshot()"),
            "SHALL 对齐 C++ SSBattle.cpp:413-420 开局广播 55，否则客户端 CpDic 无条目");
        String snapshot = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/system/BattleReconnectSnapshotService.java");
        assertTrue(snapshot.contains("GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo_VALUE"),
            "55 组包 SHALL 由重连快照承载者复用");
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
