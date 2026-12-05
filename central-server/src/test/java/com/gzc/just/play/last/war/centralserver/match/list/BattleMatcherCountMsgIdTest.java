package com.gzc.just.play.last.war.centralserver.match.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.google.protobuf.InvalidProtocolBufferException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 匹配人数刷新消息 ID 的定向回归与源码锁。
 *
 * 对齐 C++ `GSToGC.proto` 的 `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`：
 * 客户端按帧头 130 分派到 `OnNetMsg_NotifyMatchNumber`，才会刷新匹配界面的当前人数。
 */
@DisplayName("匹配人数刷新消息 ID BattleMatcherCount")
class BattleMatcherCountMsgIdTest {

    private static final int MATCHER_COUNT_MSG_ID =
        GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount_VALUE;

    private static SMapLogicCfg cfg3v3() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(1001);
        cfg.setSeatCount(6);
        cfg.setPlayerModel(Arrays.asList(3, 3));
        return cfg;
    }

    private static MatchTeam teamOf(EBattleMatchType type, int playerCount) {
        MatchTeam team = new MatchTeam(type, 1001, cfg3v3());
        for (int i = 0; i < playerCount; i++) {
            assertTrue(team.addOneUser(new FakePlayer(i + 1, "P" + (i + 1))));
        }
        return team;
    }

    private static List<FakePlayer> playersOf(MatchTeam team) {
        List<FakePlayer> result = new ArrayList<>();
        for (MatchPlayer p : team.getPlayers()) {
            result.add((FakePlayer) p);
        }
        return result;
    }

    private static GSToGC.BattleMatcherCount parse(byte[] payload) {
        try {
            return GSToGC.BattleMatcherCount.parseFrom(payload);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalStateException("Cannot parse BattleMatcherCount", e);
        }
    }

    @Test
    @DisplayName("proto default 为 130，不再是枚举首值 0")
    void protoDefaultIsMatcherCountMsgId() {
        assertEquals(130, MATCHER_COUNT_MSG_ID);
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount,
            GSToGC.BattleMatcherCount.newBuilder().build().getMsgid());
        assertNotEquals(GSToGC.MsgID.eMsgToGCFromGS_Begin,
            GSToGC.BattleMatcherCount.newBuilder().build().getMsgid());
    }

    @Test
    @DisplayName("人机匹配列表以 130 广播，帧体 msgid 同为 130 且人数语义不变")
    void vsAiBroadcastsMatcherCount() {
        MatchListVsAI list = new MatchListVsAI(cfg3v3());
        MatchTeam team = teamOf(EBattleMatchType.VsAI, 3);

        assertTrue(list.addOneTeam(team));

        for (FakePlayer p : playersOf(team)) {
            int index = p.msgIds.indexOf(MATCHER_COUNT_MSG_ID);
            assertTrue(index >= 0, "应广播 BattleMatcherCount");
            assertFalse(p.msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_Begin_VALUE));
            GSToGC.BattleMatcherCount msg = parse(p.payloads.get(index));
            assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount, msg.getMsgid());
            assertEquals(3, msg.getCount());
            assertEquals(3, msg.getMaxcount());
        }
    }

    @Test
    @DisplayName("普通匹配房间以 130 广播，帧体 msgid 同为 130 且人数语义不变")
    void nomalRoomBroadcastsMatcherCount() {
        MatchRoomNomal room = new MatchRoomNomal(cfg3v3());
        MatchTeam team = teamOf(EBattleMatchType.Nomal, 3);

        assertTrue(room.addOneTeam(team));

        for (FakePlayer p : playersOf(team)) {
            int index = p.msgIds.indexOf(MATCHER_COUNT_MSG_ID);
            assertTrue(index >= 0, "应广播 BattleMatcherCount");
            assertFalse(p.msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_Begin_VALUE));
            GSToGC.BattleMatcherCount msg = parse(p.payloads.get(index));
            assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount, msg.getMsgid());
            assertTrue(msg.getCount() >= 1);
            assertEquals(6, msg.getMaxcount());
        }
    }

    @Test
    @DisplayName("源码锁：default 与两处调用点回退到 0 或与 default 不一致即失败")
    void sourceLock() {
        String proto = readSource("common/src/main/proto/GSToGC.proto");
        int start = proto.indexOf("message BattleMatcherCount");
        int end = proto.indexOf('}', start);
        assertTrue(start >= 0 && end > start, "应能定位 BattleMatcherCount 定义");
        String block = proto.substring(start, end);
        assertTrue(block.contains("[default = eMsgToGCFromGS_NotifyBattleMatherCount]"),
            "BattleMatcherCount.msgid SHALL 带 default = eMsgToGCFromGS_NotifyBattleMatherCount");

        assertMatcherCountCallSite("central-server/src/main/java/com/gzc/just/play/last/war/"
            + "centralserver/match/list/MatchListVsAI.java");
        assertMatcherCountCallSite("central-server/src/main/java/com/gzc/just/play/last/war/"
            + "centralserver/match/list/MatchRoomNomal.java");
    }

    private static void assertMatcherCountCallSite(String relative) {
        String source = readSource(relative);
        assertTrue(source.contains("eMsgToGCFromGS_NotifyBattleMatherCount_VALUE"),
            relative + " SHALL 以 130 作为 PostMsgToAll 的 othermsgid");
        assertTrue(source.contains(".setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount)"),
            relative + " SHALL 与 proto default 一致地显式 setMsgid");
        assertFalse(source.contains("eMsgToGCFromGS_Begin"),
            relative + " SHALL NOT 回退到 0（eMsgToGCFromGS_Begin）");
    }

    private static String readSource(String relative) {
        java.nio.file.Path current = java.nio.file.Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (java.nio.file.Files.isRegularFile(current.resolve("common/pom.xml"))) {
                try {
                    return java.nio.file.Files.readString(current.resolve(relative));
                } catch (java.io.IOException e) {
                    throw new IllegalStateException("Cannot read source: " + relative, e);
                }
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }

    private static final class FakePlayer implements MatchPlayer {
        private final long userId;

        private final String nickname;

        private int teamId;

        private boolean master;

        private final UserBattleInfo battleInfo = new UserBattleInfo();

        final List<Integer> msgIds = new ArrayList<>();

        final List<byte[]> payloads = new ArrayList<>();

        FakePlayer(long userId, String nickname) {
            this.userId = userId;
            this.nickname = nickname;
        }

        @Override
        public long getUserId() {
            return userId;
        }

        @Override
        public String getNickname() {
            return nickname;
        }

        @Override
        public int getHeadId() {
            return 1;
        }

        @Override
        public int getLevel() {
            return 5;
        }

        @Override
        public int getMatchTeamId() {
            return teamId;
        }

        @Override
        public void setMatchTeamId(int teamId) {
            this.teamId = teamId;
        }

        @Override
        public boolean isMaster() {
            return master;
        }

        @Override
        public void setMaster(boolean master) {
            this.master = master;
        }

        @Override
        public UserBattleInfo getBattleInfo() {
            return battleInfo;
        }

        @Override
        public void postMsgToGc(int msgId, byte[] payload) {
            msgIds.add(msgId);
            payloads.add(payload);
        }
    }
}
