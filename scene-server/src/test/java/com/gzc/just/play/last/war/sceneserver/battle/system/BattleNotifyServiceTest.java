package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BattleNotifyService：祭坛 icon 收口")
class BattleNotifyServiceTest {

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId, GameObjectCamp camp) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10);
        }

        @Override
        protected void processAI(long currentTime, long deltaTime) {
            // 测试实现
        }
    }

    @Test
    @DisplayName("notifyHeroRebornTimes：应向用户单播当前复活价格与剩余次数")
    void notifyHeroRebornTimesShouldUnicastCurrentCostAndRemainingCount() throws Exception {
        BattleSession session = new BattleSession(22L, "notify-reborn-times");
        List<GSToGC.RebornTimes> rebornMsgs = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == 501L && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes_VALUE) {
                try {
                    rebornMsgs.add(GSToGC.RebornTimes.parseFrom(payload));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        BattleNotifyService notifyService = new BattleNotifyService(session, null);
        Hero hero = new Hero(8801L, 501L, 13001, "HeroA", "P1", GameObjectCamp.RED, 1000, 200);
        hero.die();
        hero.setGems(20);

        notifyService.notifyHeroRebornTimes(501L, hero, 0, true);

        assertEquals(1, rebornMsgs.size());
        GSToGC.RebornTimes msg = rebornMsgs.get(0);
        assertEquals(8801L, msg.getMasterguid());
        assertEquals(Hero.FIRST_BUY_REBORN_COST, msg.getGold());
        assertEquals(Hero.BASE_REBORN_TIMES, msg.getRebornTime());
        assertEquals(0, msg.getRemainTimes());
        assertTrue(msg.getSendtimes() > 0);
    }

    @Test
    @DisplayName("notifyFuryValueChanged/notifyFuryStateChanged：应向可见 watcher 广播独立怒气协议")
    void notifyFuryProtocolsShouldBroadcastToVisibleWatchers() throws Exception {
        BattleSession session = new BattleSession(20L, "notify-fury");

        long playerGuid = 301L;
        long heroGuid = 5001L;

        ConcurrentHashMap<Long, List<GSToGC.FuryVal>> furyVals = new ConcurrentHashMap<>();
        ConcurrentHashMap<Long, List<GSToGC.FuryState>> furyStates = new ConcurrentHashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    GSToGC.FuryVal msg = GSToGC.FuryVal.parseFrom(payload);
                    furyVals.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    GSToGC.FuryState msg = GSToGC.FuryState.parseFrom(payload);
                    furyStates.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroA", "P1", GameObjectCamp.RED, 1000, 100);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        hero.setCurrentFuryValue(100);
        hero.tryEnterFuryRunState(1000L);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.getSightSystem().tick(1000L,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        furyVals.clear();
        furyStates.clear();

        BattleNotifyService notifyService = new BattleNotifyService(session, session.getSightSystem());
        notifyService.notifyFuryStateChanged(heroGuid);
        notifyService.notifyFuryValueChanged(heroGuid);

        List<GSToGC.FuryState> stateMsgs = furyStates.get(playerGuid);
        assertNotNull(stateMsgs, "可见 watcher 应收到 FuryState 广播");
        GSToGC.FuryState stateMsg = stateMsgs.get(stateMsgs.size() - 1);
        assertEquals(heroGuid, stateMsg.getGuid());
        assertEquals(Hero.FURY_STATE_RUN, stateMsg.getState());

        List<GSToGC.FuryVal> valueMsgs = furyVals.get(playerGuid);
        assertNotNull(valueMsgs, "可见 watcher 应收到 FuryVal 广播");
        GSToGC.FuryVal valueMsg = valueMsgs.get(valueMsgs.size() - 1);
        assertEquals(heroGuid, valueMsg.getGuid());
        assertEquals(0, valueMsg.getFury());
    }

    @Test
    @DisplayName("sendFuryValueSnapshotToWatcher/sendFuryStateSnapshotToWatcher：应向重连玩家单播自己英雄怒气快照")
    void sendFurySnapshotsToWatcherShouldUnicastHeroFuryStateAndValue() throws Exception {
        BattleSession session = new BattleSession(23L, "notify-fury-reconnect");

        long playerGuid = 302L;
        long heroGuid = 5002L;
        List<GSToGC.FuryVal> furyVals = new ArrayList<>();
        List<GSToGC.FuryState> furyStates = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    furyVals.add(GSToGC.FuryVal.parseFrom(payload));
                } else if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    furyStates.add(GSToGC.FuryState.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroB", "P2", GameObjectCamp.BLUE, 1000, 100);
        hero.initialize();
        hero.setCurrentFuryValue(77);
        hero.setFuryState(Hero.FURY_STATE_FULL);

        BattleNotifyService notifyService = new BattleNotifyService(session, session.getSightSystem());
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, hero);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, hero);

        assertEquals(1, furyVals.size());
        assertEquals(heroGuid, furyVals.get(0).getGuid());
        assertEquals(hero.getCurrentFuryValue(), furyVals.get(0).getFury());

        assertEquals(1, furyStates.size());
        assertEquals(heroGuid, furyStates.get(0).getGuid());
        assertEquals(Hero.FURY_STATE_FULL, furyStates.get(0).getState());
    }

    @Test
    @DisplayName("updateAltarHeldNpcIcon：应更新运行态并向可见 watcher 广播 add/del")
    void updateAltarHeldNpcIconShouldBroadcastAddAndDel() throws Exception {



        UnitConfigManager.UnitConfig altarCfg = new UnitConfigManager.UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        UnitConfigManager.getInstance().registerNpcConfig(21023, altarCfg);

        BattleSession session = new BattleSession(21L, "notify-altar-icon");

        long playerGuid = 401L;
        long heroGuid = 6001L;
        long altarGuid = 7001L;
        int holdNpcType = 22001;

        ConcurrentHashMap<Long, List<GSToGC.NotifyAltarBSIco>> altarIcons = new ConcurrentHashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE) {
                try {
                    GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.parseFrom(payload);
                    altarIcons.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroA", "P1", GameObjectCamp.RED, 1000, 200);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        TestNpc altar = new TestNpc(altarGuid, 21023, GameObjectCamp.BLUE);
        altar.initialize();
        altar.setVisible(true);
        altar.setActive(true);
        altar.setPosX(15);
        altar.setPosZ(0);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(altar);

        long nowMillis = 1000L;
        session.getSightSystem().tick(nowMillis,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        altarIcons.clear();
        session.updateAltarHeldNpcIcon(altarGuid, holdNpcType, heroGuid, true);

        assertTrue(altar.hasHoldNpcState(), "启用后应写入祭坛持有图标状态");
        assertEquals(holdNpcType, altar.getHoldNpcObjectType());
        List<GSToGC.NotifyAltarBSIco> addMsgs = altarIcons.get(playerGuid);
        assertNotNull(addMsgs, "可见 watcher 应收到 icon add 广播");
        GSToGC.NotifyAltarBSIco addMsg = addMsgs.get(addMsgs.size() - 1);
        assertEquals((int) altarGuid, addMsg.getAltarid());
        assertEquals(holdNpcType, addMsg.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_ADD, addMsg.getOptype());

        altarIcons.clear();
        session.updateAltarHeldNpcIcon(altarGuid, 0, 0, false);

        assertFalse(altar.hasHoldNpcState(), "关闭后应清空祭坛持有图标状态");
        List<GSToGC.NotifyAltarBSIco> delMsgs = altarIcons.get(playerGuid);
        assertNotNull(delMsgs, "可见 watcher 应收到 icon del 广播");
        GSToGC.NotifyAltarBSIco delMsg = delMsgs.get(delMsgs.size() - 1);
        assertEquals((int) altarGuid, delMsg.getAltarid());
        assertEquals(holdNpcType, delMsg.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_DEL, delMsg.getOptype());
    }
}
