package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.Map;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntKey;
import dagger.multibindings.IntoMap;
import dagger.multibindings.Multibinds;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAbsorbMonsterMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAutoAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyRebornHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskEnterBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGasExplosionMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGuideStepCompMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskLockTargetMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveDirMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMovePosMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskQuickBattleEndMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectRunePageMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSellGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskStopMoveMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskTrySelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseSkillMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportAltarStrawSolderMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportLoadBattleCompleteMessageHandler;

/**
 * 战斗内消息路由注册表（编译期装配元数据）。
 *
 * <p>按「战斗类型 × 来源命名空间」分出 4 张 {@code @IntKey} 表：通用 / 引导战 × GC / GS，
 * 各由一个独立 qualifier 限定（Dagger 不允许单个依赖叠加多个 {@code @Qualifier}）。
 * 重复 {@code @IntKey} 在同一表内由 Dagger 编译期判定为冲突，满足 A5 的唯一归属要求。
 *
 * <p>基线核实确认现有 22 个 case 的常量全部定义在 {@code GCToSS.MsgNum} 中，故本 change
 * 全部登记到 {@link NormalGcMessages} 表；GS 与引导战表以 {@link Multibinds} 声明为空预留。
 */
@Module
public abstract class BattleMessageRoutingModule {

    @Multibinds
    @NormalGcMessages
    abstract Map<Integer, BattleMessageHandler> gcNormalMessages();

    @Multibinds
    @NormalGsMessages
    abstract Map<Integer, BattleMessageHandler> gsNormalMessages();

    @Multibinds
    @GuideGcMessages
    abstract Map<Integer, BattleMessageHandler> gcGuideMessages();

    @Multibinds
    @GuideGsMessages
    abstract Map<Integer, BattleMessageHandler> gsGuideMessages();

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE)
    abstract BattleMessageHandler bindAskEnterBattle(AskEnterBattleMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE)
    abstract BattleMessageHandler bindAskMoveDir(AskMoveDirMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE)
    abstract BattleMessageHandler bindAskStopMove(AskStopMoveMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE)
    abstract BattleMessageHandler bindAskBuyGoods(AskBuyGoodsMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE)
    abstract BattleMessageHandler bindAskUseGoods(AskUseGoodsMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE)
    abstract BattleMessageHandler bindAskSellGoods(AskSellGoodsMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE)
    abstract BattleMessageHandler bindAskMoveGoods(AskMoveGoodsMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE)
    abstract BattleMessageHandler bindAskBuyRebornHero(AskBuyRebornHeroMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE)
    abstract BattleMessageHandler bindAskTrySelectHero(AskTrySelectHeroMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE)
    abstract BattleMessageHandler bindAskSelectHero(AskSelectHeroMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE)
    abstract BattleMessageHandler bindAskSelectRunePage(AskSelectRunePageMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE)
    abstract BattleMessageHandler bindReportLoadBattleComplete(ReportLoadBattleCompleteMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE)
    abstract BattleMessageHandler bindAskAbsorbMonster(AskAbsorbMonsterMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE)
    abstract BattleMessageHandler bindAskMovePos(AskMovePosMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE)
    abstract BattleMessageHandler bindAskLockTarget(AskLockTargetMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE)
    abstract BattleMessageHandler bindAskUseSkill(AskUseSkillMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE)
    abstract BattleMessageHandler bindAskQuickBattleEnd(AskQuickBattleEndMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE)
    abstract BattleMessageHandler bindAskGuideStepComp(AskGuideStepCompMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE)
    abstract BattleMessageHandler bindAskGasExplosion(AskGasExplosionMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE)
    abstract BattleMessageHandler bindReportAltarStrawSolder(ReportAltarStrawSolderMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE)
    abstract BattleMessageHandler bindAskAttack(AskAttackMessageHandler impl);

    @Binds
    @IntoMap
    @NormalGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE)
    abstract BattleMessageHandler bindAskAutoAttack(AskAutoAttackMessageHandler impl);
}
