package com.gzc.just.play.last.war.centralserver.match.team;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.google.protobuf.MessageLite;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 移植 C++ CCSMatchTeam 的回归测试。
 */
@DisplayName("匹配队伍 CCSMatchTeam")
class MatchTeamTest {

    private static SMapLogicCfg cfg3v3() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(1001);
        cfg.setSeatCount(6);
        cfg.setPlayerModel(Arrays.asList(3, 3));
        return cfg;
    }

    private static MatchTeam newTeam() {
        return new MatchTeam(EBattleMatchType.VsAI, 1001, cfg3v3());
    }

    @Test
    @DisplayName("单人加入收到 222 与 223 并成为队长")
    void addFirstUserReceives222And223() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer p = new FakePlayer(1L, "Alice");

        assertTrue(team.addOneUser(p));
        assertTrue(p.isMaster());
        assertEquals(team.getTeamId(), p.getMatchTeamId());

        GSToGC.NotifyMatchTeamBaseInfo base = p.parseFirst(GSToGC.NotifyMatchTeamBaseInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE);
        assertEquals(team.getTeamId(), base.getTeamid());
        assertEquals(EBattleMatchType.VsAI.getValue(), base.getMatchtype());
        assertEquals(1001, base.getMapid());

        GSToGC.NotifyMatchTeamPlayerInfo info = p.parseFirst(GSToGC.NotifyMatchTeamPlayerInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE);
        assertEquals(0, info.getPostion());
        assertEquals("Alice", info.getNickname());
        assertTrue(info.getIsInsert());
    }

    @Test
    @DisplayName("容量校验：3v3 一队最多 3 人")
    void capacityLimitedByPlayerModel() {
        MatchTeam team = newTeam();
        for (int i = 1; i <= 3; i++) {
            assertTrue(team.addOneUser(new FakePlayer(i, "P" + i)));
        }
        FakePlayer fourth = new FakePlayer(4L, "P4");
        assertFalse(team.addOneUser(fourth));
        assertTrue(fourth.sent.isEmpty(), "被拒时不应下发消息");
        assertEquals(3, team.getPlayerCount());
    }

    @Test
    @DisplayName("第二人加入时与已有队员互播 223")
    void broadcastBetweenMembers() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        FakePlayer b = new FakePlayer(2L, "Bob");
        team.addOneUser(a);
        team.addOneUser(b);

        List<GSToGC.NotifyMatchTeamPlayerInfo> bInfos = b.parseAll(GSToGC.NotifyMatchTeamPlayerInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE);
        assertEquals(2, bInfos.size());
        assertEquals("Alice", bInfos.get(0).getNickname());
        assertEquals(0, bInfos.get(0).getPostion());
        assertEquals("Bob", bInfos.get(1).getNickname());
        assertEquals(1, bInfos.get(1).getPostion());

        List<GSToGC.NotifyMatchTeamPlayerInfo> aInfos = a.parseAll(GSToGC.NotifyMatchTeamPlayerInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamPlayerInfo_VALUE);
        assertEquals(2, aInfos.size(), "a 先收到自己加入时的 223，再收到 b 加入时推送的 223");
        assertEquals("Alice", aInfos.get(0).getNickname());
        assertEquals("Bob", aInfos.get(1).getNickname());
        assertEquals(1, aInfos.get(1).getPostion());
    }

    @Test
    @DisplayName("解散时每位队员收到 teamid=0 的 222")
    void dissolveSendsClearedBaseInfo() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        FakePlayer b = new FakePlayer(2L, "Bob");
        team.addOneUser(a);
        team.addOneUser(b);

        assertTrue(team.dissolve(a));
        assertFalse(a.isMaster());
        assertEquals(0, a.getMatchTeamId());

        for (FakePlayer p : new FakePlayer[]{a, b}) {
            List<GSToGC.NotifyMatchTeamBaseInfo> infos = p.parseAll(GSToGC.NotifyMatchTeamBaseInfo.class,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE);
            GSToGC.NotifyMatchTeamBaseInfo last = infos.get(infos.size() - 1);
            assertEquals(0, last.getTeamid());
            assertEquals(EBattleMatchType.None.getValue(), last.getMatchtype());
            assertEquals(0, last.getMapid());
        }
    }

    @Test
    @DisplayName("非队长解散应被拒绝")
    void dissolveRejectedWhenNotMaster() {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        FakePlayer b = new FakePlayer(2L, "Bob");
        team.addOneUser(a);
        team.addOneUser(b);

        assertFalse(team.dissolve(b));
    }

    @Test
    @DisplayName("匹配开关下发 224 并切换 inMatch")
    void switchMatchSends224() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        team.addOneUser(a);

        assertFalse(team.isInMatch());
        team.switchMatch(true);
        assertTrue(team.isInMatch());
        assertFalse(team.isCanMatch());

        GSToGC.NotifyMatchTeamSwitch sw = a.parseFirst(GSToGC.NotifyMatchTeamSwitch.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamSwitch_VALUE);
        assertTrue(sw.getStartflag());
    }

    @Test
    @DisplayName("移除队员时移除者收到 teamid=0 的 222")
    void removeOneUserNotifiesRemaining() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        FakePlayer b = new FakePlayer(2L, "Bob");
        team.addOneUser(a);
        team.addOneUser(b);

        assertTrue(team.removeOneUser(b));
        assertEquals(1, team.getPlayerCount());

        List<GSToGC.NotifyMatchTeamBaseInfo> bBase = b.parseAll(GSToGC.NotifyMatchTeamBaseInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE);
        assertEquals(0, bBase.get(bBase.size() - 1).getTeamid());
    }

    @Test
    @DisplayName("PushDataOnlinePlayer 仅对已 stop 的玩家补发")
    void pushDataOnlinePlayerOnlyForStopped() throws Exception {
        MatchTeam team = newTeam();
        FakePlayer a = new FakePlayer(1L, "Alice");
        team.addOneUser(a);

        assertFalse(team.pushDataOnlinePlayer(a));

        team.stop(a);
        assertFalse(team.isCanMatch());
        assertTrue(team.pushDataOnlinePlayer(a));
        assertTrue(team.isCanMatch());

        List<GSToGC.NotifyMatchTeamBaseInfo> infos = a.parseAll(GSToGC.NotifyMatchTeamBaseInfo.class,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyMatchTeamBaseInfo_VALUE);
        assertEquals(team.getTeamId(), infos.get(infos.size() - 1).getTeamid());
    }

    @Test
    @DisplayName("teamId 自增")
    void teamIdIncrements() {
        assertTrue(newTeam().getTeamId() < newTeam().getTeamId());
    }

    private static final class FakePlayer implements MatchPlayer {
        private final long userId;

        private final String nickname;

        private int teamId;

        private boolean master;

        private final UserBattleInfo battleInfo = new UserBattleInfo();

        final List<Sent> sent = new ArrayList<>();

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
            sent.add(new Sent(msgId, payload));
        }

        <T extends MessageLite> List<T> parseAll(Class<T> type, int msgId) throws Exception {
            List<T> result = new ArrayList<>();
            Method parseFrom = type.getMethod("parseFrom", byte[].class);
            for (Sent s : sent) {
                if (s.msgId != msgId) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                T parsed = (T) parseFrom.invoke(null, s.payload);
                result.add(parsed);
            }
            return result;
        }

        <T extends MessageLite> T parseFirst(Class<T> type, int msgId) throws Exception {
            List<T> all = parseAll(type, msgId);
            assertFalse(all.isEmpty(), "未收到 msgId=" + msgId + " 的消息");
            return all.get(0);
        }

        static final class Sent {
            final int msgId;

            final byte[] payload;

            Sent(int msgId, byte[] payload) {
                this.msgId = msgId;
                this.payload = payload;
            }
        }
    }
}
