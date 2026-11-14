package com.gzc.just.play.last.war.robotclient.di;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.robotclient.handler.AskRetHandler;
import com.gzc.just.play.last.war.robotclient.handler.BSAddrResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.BSLoginCheckHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleBaseInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleFinishHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleHeroInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleSeatInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleStateChangeHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleTryHeroHandler;
import com.gzc.just.play.last.war.robotclient.handler.GameObjectAppearHandler;
import com.gzc.just.play.last.war.robotclient.handler.GateAddrResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.HeartbeatResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.HeroListHandler;
import com.gzc.just.play.last.war.robotclient.handler.HpChangeHandler;
import com.gzc.just.play.last.war.robotclient.handler.LoginResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.MoveResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyHPInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyHeroInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyMPInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.SkillResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.UserBaseInfoHandler;

/**
 * robot-client 21 个 {@code @MessageHandler} 的编译期显式集合。
 *
 * <p>8.2b-2b 试点：这 21 个 handler 均为无参构造、零 {@code @Autowired} 依赖，故可直接由
 * Dagger 以 {@code @IntoSet} 构造，SHALL NOT 依赖运行时容器扫描。后续模块按此模板接入；
 * 带依赖的 handler SHALL 先经 seed 或 8.2d-2 把依赖接进图，SHALL NOT 用 {@code new} 硬构造。
 */
@Module
public final class RobotHandlerModule {

    private RobotHandlerModule() {
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideAskRetHandler() {
        return new AskRetHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBSAddrResponseHandler() {
        return new BSAddrResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBSLoginCheckHandler() {
        return new BSLoginCheckHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleBaseInfoHandler() {
        return new BattleBaseInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleFinishHandler() {
        return new BattleFinishHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleHeroInfoHandler() {
        return new BattleHeroInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleSeatInfoHandler() {
        return new BattleSeatInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleStateChangeHandler() {
        return new BattleStateChangeHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideBattleTryHeroHandler() {
        return new BattleTryHeroHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideGameObjectAppearHandler() {
        return new GameObjectAppearHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideGateAddrResponseHandler() {
        return new GateAddrResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideHeartbeatResponseHandler() {
        return new HeartbeatResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideHeroListHandler() {
        return new HeroListHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideHpChangeHandler() {
        return new HpChangeHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideLoginResponseHandler() {
        return new LoginResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideMoveResponseHandler() {
        return new MoveResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideNotifyHPInfoHandler() {
        return new NotifyHPInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideNotifyHeroInfoHandler() {
        return new NotifyHeroInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideNotifyMPInfoHandler() {
        return new NotifyMPInfoHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideSkillResponseHandler() {
        return new SkillResponseHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideUserBaseInfoHandler() {
        return new UserBaseInfoHandler();
    }
}
