package com.gzc.just.play.last.war.centralserver.battle;

import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerTrySendMsg;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfg;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.hero.UserHero;
import com.gzc.just.play.last.war.centralserver.hero.UserHeroRepository;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 引导战专属结算回归（Scenario S21 / S22 / S24 / S25 / S26 / S27）。
 *
 * <p>用 mock 依赖捕获 24581 下发、用真实 {@link GuideStepDao} 验证进度写回，
 * 用 {@link BattleSettlementService} 验证按 battleType 分流。</p>
 */
@DisplayName("GuideBattleSettlementService：专属结算与奖励（S21/S22/S24/S25/S26/S27）")
class GuideBattleSettlementServiceTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private JdbcTemplate jdbc;

    private GuideStepDao dao;

    private UserStatusService userStatusService;

    private UserHeroRepository userHeroRepository;

    private ServerConnectionManager connectionManager;

    private DevUnlockCfgManager devUnlockCfgManager;

    private GuideAwardCfgManager awardCfgManager;

    private User user;

    private GuideBattleSettlementService service;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_COUNT_GUIDE_ROW), eq(Long.class), anyLong()))
            .thenReturn(1L);
        dao = new GuideStepDao();
        dao.configure(jdbc);
        user = new User();
        user.setGold(0L);
        user.setGems(0L);
        user.setExp(0L);
        userStatusService = mock(UserStatusService.class);
        when(userStatusService.getUserInfoObject(USER_ID)).thenReturn(user);
        when(userStatusService.resolveNsidByUserId(USER_ID)).thenReturn(NSID);
        userHeroRepository = mock(UserHeroRepository.class);
        connectionManager = mock(ServerConnectionManager.class);
        answerTrySendMsg(connectionManager, true);
        CentralServerConnector connector = mock(CentralServerConnector.class);
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        devUnlockCfgManager = mock(DevUnlockCfgManager.class);
        awardCfgManager = mock(GuideAwardCfgManager.class);
        service = new GuideBattleSettlementService();
        service.configure(awardCfgManager, dao, userStatusService, userHeroRepository,
            connector, devUnlockCfgManager);
    }

    @Test
    @DisplayName("S21 Guide1 SHALL 分流到专属结算，Match SHALL 继续泛型")
    void s21_guide1ShallDelegateAndMatchShallStayGeneric() {
        BattleSettlementService generic = new BattleSettlementService();
        QuestManager questManager = mock(QuestManager.class);
        generic.configure(userStatusService, questManager, null, null);
        generic.configureGuideSettlement(service);
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(0, 0, 0, 0, 0));

        int settled = generic.settleBattle(battle(BattleType.Guide1), finishBattle());
        assertEquals(1, settled, "Guide1 SHALL 由专属结算承接");
        verify(questManager, never()).updateQuestProgress(anyLong(), anyString(), anyInt());

        BattleSettlementService matchService = new BattleSettlementService();
        matchService.configure(userStatusService, questManager, null, null);
        matchService.configureGuideSettlement(service);
        matchService.settleBattle(battle(BattleType.Match), finishBattle());
        verify(questManager).updateQuestProgress(anyLong(), anyString(), anyInt());
    }

    @Test
    @DisplayName("S22 专属结算 SHALL NOT 做战绩 / 成就 / 任务分发")
    void s22_guideSettlementShallNotDoGenericDispatch() {
        BattleSettlementService generic = new BattleSettlementService();
        QuestManager questManager = mock(QuestManager.class);
        generic.configure(userStatusService, questManager, null, null);
        generic.configureGuideSettlement(service);
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(0, 0, 0, 0, 0));

        generic.settleBattle(battle(BattleType.Guide1), finishBattle());

        verify(questManager, never()).updateQuestProgress(anyLong(), anyString(), anyInt());
        assertEquals(0L, user.getGold());
    }

    @Test
    @DisplayName("S24 已完成任务或引导已结束 SHALL 跳过结算")
    void s24_completedTaskShallSkipSettlement() {
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(1001, 2540, 150, 0, 0));
        loadSteps(",1001");
        service.settleGuideBattle(battle(BattleType.Guide1), finishBattle());
        assertEquals(0L, user.getGold());
        verify(connectionManager, never()).trySendMsg(any(), anyInt(), any(), any());

        loadSteps(",1001,ok");
        service.settleGuideBattle(battle(BattleType.Guide1), finishBattle());
        assertEquals(0L, user.getGold());
    }

    @Test
    @DisplayName("S25 资源与 awardlist SHALL 逐项对齐")
    void s25_awardsShallBeAppliedAndBroadcast() throws Exception {
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(1001, 2540, 150, 60001, 0));
        loadSteps("");

        service.settleGuideBattle(battle(BattleType.Guide1), finishBattle());

        assertEquals(2540L, user.getGold());
        assertEquals(150L, user.getExp());
        ArgumentCaptor<UserHero> heroCaptor = ArgumentCaptor.forClass(UserHero.class);
        verify(userHeroRepository).save(heroCaptor.capture());
        assertEquals(60001, heroCaptor.getValue().getHeroId());
        assertEquals(UserHero.PERSIST_TIME_ALWAYS, heroCaptor.getValue().getHeroEndTime());

        GSToGC.GuideAward award = null;
        for (CSToGS.OrderPostToGC order : capturedOrders()) {
            if (order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_GuideAward_VALUE) {
                award = GSToGC.GuideAward.parseFrom(order.getOthermsg());
            }
        }
        assertTrue(award != null, "SHALL 下发 302");
        assertEquals(2, award.getAwardlistCount());
        assertEquals(GSToGC.GuideAward.dtype.type_gold, award.getAwardlist(0).getDt());
        assertEquals(2540, award.getAwardlist(0).getIdxn());
        assertEquals(GSToGC.GuideAward.dtype.type_goodsid, award.getAwardlist(1).getDt());
        assertEquals(60001, award.getAwardlist(1).getIdxn());
    }

    @Test
    @DisplayName("S26 只有 exp 时 SHALL NOT 下发 302")
    void s26_expOnlyShallNotBroadcastAward() {
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(1001, 0, 150, 0, 0));
        loadSteps("");
        service.settleGuideBattle(battle(BattleType.Guide1), finishBattle());
        assertEquals(150L, user.getExp());
        for (CSToGS.OrderPostToGC order : capturedOrders()) {
            assertFalse(order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_GuideAward_VALUE);
        }
    }

    @Test
    @DisplayName("S27 结算后 SHALL 重下发 300 并写回")
    void s27_settlementShallRepostGuideStepsAndFlush() throws Exception {
        when(awardCfgManager.getGuideAwardInfo(anyInt())).thenReturn(cfg(1001, 0, 0, 0, 0));
        loadSteps("");
        service.settleGuideBattle(battle(BattleType.Guide1), finishBattle());

        assertEquals(List.of(1001), dao.completedTaskIds(USER_ID));
        GSToGC.GuideCSStepInfo stepInfo = null;
        for (CSToGS.OrderPostToGC order : capturedOrders()) {
            if (order.getOthermsgid() == GuideProgressConsts.MSG_ID_GUIDE_RESP) {
                stepInfo = GSToGC.GuideCSStepInfo.parseFrom(order.getOthermsg());
            }
        }
        assertTrue(stepInfo != null, "SHALL 重下发 300");
        assertFalse(stepInfo.getAllcomp());
        assertEquals(List.of(1001), stepInfo.getTaskidList());
        verify(jdbc).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), eq(",1001"), eq(USER_ID));
        verify(userStatusService).updateUserInfo(user);
    }

    private GuideAwardCfg cfg(int taskId, int gold, int exp, int heroid, int diamond) {
        GuideAwardCfg cfg = new GuideAwardCfg();
        cfg.setTaskId(taskId);
        cfg.setGold(gold);
        cfg.setExp(exp);
        cfg.setHeroid(heroid);
        cfg.setDiamond(diamond);
        return cfg;
    }

    private Battle battle(BattleType type) {
        Battle battle = new Battle();
        battle.setBattleId(5001L);
        battle.setMapId(1000);
        battle.setBattleType(type);
        battle.setPlayers(Set.of(USER_ID));
        return battle;
    }

    private SSToCS.FinishBattle finishBattle() {
        return SSToCS.FinishBattle.newBuilder()
            .setBattleid(5001L)
            .addBattelUserDataList(SSToCS.FinishBattle.BattleUserData.newBuilder()
                .setGuid(USER_ID).build())
            .build();
    }

    private void loadSteps(String saved) {
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), anyLong()))
            .thenReturn(saved);
        dao.loadSteps(USER_ID);
    }

    private List<CSToGS.OrderPostToGC> capturedOrders() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager, org.mockito.Mockito.atLeastOnce()).trySendMsg(
            eq(ConnectionServerType.GATE_SERVER), eq(GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC),
            captor.capture(), any());
        List<CSToGS.OrderPostToGC> result = new ArrayList<>();
        for (Object value : captor.getAllValues()) {
            result.add((CSToGS.OrderPostToGC) value);
        }
        return result;
    }
}
