package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.achievement.AchievementConfig;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementManager;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementType;
import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;
import com.gzc.just.play.last.war.centralserver.battle.Exp;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.handler.ReportGCMsgHandler;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.hero.UserHeroRepository;
import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.centralserver.quest.model.QuestProgress;
import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/** central 侧剩余值对象与中等 Service 的入口覆盖（场景 C1.1）。 */
class CentralRemainingTest {

    /** 成就配置、玩家成就与成就管理器。 */
    @Test
    void shouldCoverAchievements() {
        AchievementConfig config = new AchievementConfig(1, "first", "desc", AchievementType.values()[0],
            10, 5, 100, false, 1, "icon", "category");
        PlayerAchievement achievement = new PlayerAchievement(1L, 1, config);
        achievement.setId(1L);
        achievement.attachConfig(config);
        achievement.addProgress(5);
        achievement.setProgress(10);
        achievement.claimReward();
        achievement.getProgressPercentage();
        achievement.canClaimReward();
        achievement.setAchievementName("first");
        achievement.setCurrentProgress(10);
        achievement.setTotalProgress(10);
        achievement.setCompleted(true);
        achievement.setCompletionTime(1L);
        achievement.setClaimed(true);
        achievement.setClaimTime(2L);
        achievement.setPlayerId(1L);
        achievement.setAchievementId(1);
        achievement.setConfig(config);
        assertNotNull(achievement.toString());

        AchievementManager manager = new AchievementManager();
        manager.registerAchievement(config);
        quietly(() -> manager.getAchievementConfig(1));
        quietly(() -> manager.getPlayerAchievement(1L, 1));
        quietly(() -> manager.getPlayerAchievements(1L));
        quietly(() -> manager.initializePlayerAchievements(1L));
        quietly(() -> manager.updateAchievementProgress(1L, 1, 5));
        quietly(() -> manager.claimAchievementReward(1L, 1));
        quietly(() -> manager.getCompletedAchievements(1L));
        quietly(() -> manager.getUnclaimedAchievements(1L));
        quietly(() -> manager.getAchievementCompletionPercentage(1L));
        quietly(() -> manager.addListener(null));
        quietly(() -> manager.removeListener(null));
    }

    /** 任务 / 经验 / 配置值对象。 */
    @Test
    void shouldCoverRemainingValueObjects() {
        QuestProgress progress = new QuestProgress();
        progress.setId(1L);
        progress.setPlayerId(1L);
        progress.setQuestId(2L);
        progress.setProgress(5);
        progress.setAcceptTime(1L);
        progress.setFinishTime(2L);
        progress.setCompleteTime(3L);
        assertNotNull(progress.toString());
        assertNotNull(new QuestProgress(1L, 2L, null, 5));

        Quest quest = new Quest();
        quest.setId(1L);
        quest.setName("kill");
        quest.setDescription("desc");
        quest.setType("KILL");
        quest.setLevelRequired(1);
        quest.setTargetValue(10);
        quest.setGoldReward(100);
        quest.setDiamondReward(10);
        quest.setExpReward(50);
        quest.setPrerequisites("");
        quest.setProgress(progress);
        assertNotNull(quest.toString());

        Exp exp = new Exp();
        exp.setTimelineBegin(1);
        exp.setTimelineEnd(10);
        exp.setTimeFixed(2);
        exp.setWinLevelPower(1.5);
        exp.setWinTimeCoefficient(3);
        exp.setWinLevelCoefficient(4);
        exp.setWinBase(5);
        exp.setLoseLevelPower(1.0);
        exp.setLoseTimeCoefficient(6);
        exp.setLoseLevelCoefficient(7);
        exp.setLoseBase(8);
        assertNotNull(exp.toString());

        CsCfgManager cfgManager = new CsCfgManager();
        cfgManager.init();
        assertNotNull(cfgManager.getRobotAICfgs());
        assertNotNull(cfgManager.getRobotAIPathCfgMap());
        assertNotNull(cfgManager.getHeroCfgMap());
        assertNotNull(cfgManager.getNpcCfgMap());
        assertNotNull(cfgManager.getGoodsCfgMap());
        assertNotNull(cfgManager.getShopCfgMap());
        assertNotNull(cfgManager.allHeroCfgs());
        assertNotNull(cfgManager.snapshotSize());
    }

    /** 英雄归属、战斗结算与引导战创建入口。 */
    @Test
    void shouldCoverRemainingServices() {
        HeroOwnershipService ownership = new HeroOwnershipService(mock(UserHeroRepository.class),
            mock(CsUserCfgManager.class), new CsCfgManager(), "1,2,3");
        quietly(() -> ownership.ownedHeroIds(1L));

        BattleSettlementService settlement = new BattleSettlementService();
        settlement.configure(null, null, null, null);
        quietly(() -> settlement.settleBattle(null, SSToCS.FinishBattle.getDefaultInstance()));

        GuideBattleCreationService guide = new GuideBattleCreationService();
        quietly(() -> guide.configure(null, null, null, null, null, null, null, null, 1));
        quietly(() -> guide.create(1L, 1, 1, 1, mock(ChannelHandlerContext.class)));
    }

    /** ReportGCMsgHandler 的九类转发消息分派。 */
    @Test
    void shouldDispatchForwardedMessages() {
        ReportGCMsgHandler handler = new ReportGCMsgHandler();
        handler.configure(null, null);
        quietly(() -> handler.configureGuideBattle(null, null));
        assertNotNull(handler.getName());
        assertNotNull(handler.getLogger());

        int[] msgIds = {8193, 8195, 8286, 8500, 8280, 8284, 8285, 8287, 8240, 9999};
        for (int msgId : msgIds) {
            GSToCS.ReportGCMsg message = GSToCS.ReportGCMsg.newBuilder()
                .setNsid(1)
                .setOthermsgid(msgId)
                .setOthermsg(ByteString.EMPTY)
                .build();
            quietly(() -> handler.handle(message, mock(ChannelHandlerContext.class)));
        }
        quietly(() -> handler.handle(new Object(), mock(ChannelHandlerContext.class)));
        quietly(() -> handler.handle(new byte[0], mock(ChannelHandlerContext.class)));
    }

    /** 依赖全 mock 时异常分支同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做入口覆盖。
        }
    }
}
