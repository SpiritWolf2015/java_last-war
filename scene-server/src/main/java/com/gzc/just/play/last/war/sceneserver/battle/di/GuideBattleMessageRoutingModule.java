package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntKey;
import dagger.multibindings.IntoMap;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.GuideStepCompGuideMessageHandler;

/**
 * 引导战专属消息处理器表（{@link GuideGcMessages}）的编译期装配元数据。
 *
 * <p>只登记引导战专属 / 覆盖 handler，通用 handler 不重复登记；未命中的 msgId 由
 * {@code BattleMessageRouter} 回落通用表。新增引导战差异只需在此增加绑定，不改分发函数（OCP）。
 * 本 change 以 {@code AskGuideStepComp} 作为可观测覆盖，验证差异化机制生效。
 */
@Module
public abstract class GuideBattleMessageRoutingModule {

    @Binds
    @IntoMap
    @GuideGcMessages
    @IntKey(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE)
    abstract BattleMessageHandler bindGuideStepComp(GuideStepCompGuideMessageHandler impl);
}
