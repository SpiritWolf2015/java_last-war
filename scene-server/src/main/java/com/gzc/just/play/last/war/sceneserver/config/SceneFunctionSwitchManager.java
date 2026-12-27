package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * SS 进程级功能开关（对齐 C++ {@code SSFuncSwitch}）。
 *
 * <p>C++ {@code SSCfgMgr.h:38-57} 的构造 {@code clear()} 把六个字段全部清零，
 * 即默认全关，必须等 CS 下发 {@code CSToSS.SSGameFuncSwitch}(16426) 才打开。
 * SS 接收侧 {@code SSCfgMgr.cpp:1678-1688} 逐字段按 {@code >0} 转 bool，本类保持一致。</p>
 *
 * <p>生命周期由编译期 DI 图根组件持有（{@code ProcessSingletonSeed} +
 * {@code ProcessSingletonModule} 的 {@code @Provides @Singleton}），
 * SHALL NOT 用 {@code @Component} / {@code getInstance()} / 容器反查。</p>
 */
@Singleton
public class SceneFunctionSwitchManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public SceneFunctionSwitchManager() {
    }

    private boolean logSwitch;

    private boolean gmSwitch;

    private boolean solderSwitch;

    private boolean monsterSwitch;

    private boolean altarSwitch;

    private int logRefreshTime;

    /**
     * 构造一个六字段全开的实例，等价于 CS 下发一条六字段全 1 的 {@code SSGameFuncSwitch}。
     *
     * <p>仅供 {@code BattleAssembler.forStandalone} 的单测默认装配与直接
     * {@code new BattleSpawnSystem(...)} 的历史测试使用，保持「CS 已下发开关」这一既有前提；
     * 生产链 SHALL 只由 {@link #update(CSToSS.SSGameFuncSwitch)} 驱动，SHALL NOT 调用本方法。
     */
    public static SceneFunctionSwitchManager allEnabled() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        manager.logSwitch = true;
        manager.gmSwitch = true;
        manager.solderSwitch = true;
        manager.monsterSwitch = true;
        manager.altarSwitch = true;
        manager.logRefreshTime = 120000;
        return manager;
    }

    /** 用 CS 下发的开关消息覆盖当前状态；逐字段 {@code >0} 视为开启。 */
    public void update(CSToSS.SSGameFuncSwitch msg) {
        if (msg == null) {
            return;
        }
        logSwitch = msg.getLogWitch() > 0;
        gmSwitch = msg.getGmWitch() > 0;
        solderSwitch = msg.getSolderwitch() > 0;
        monsterSwitch = msg.getMonsterwitch() > 0;
        altarSwitch = msg.getAltarsolderwitch() > 0;
        logRefreshTime = Math.max(0, msg.getLogrefshtime());
    }

    /** 常规兵线小兵开关（C++ {@code solderSwitch → OnBornNPCFunc}）。 */
    public boolean isSolderEnabled() {
        return solderSwitch;
    }

    /** 祭坛兵开关（C++ {@code altarSwitch → DoAltarBornMonster}）。 */
    public boolean isAltarEnabled() {
        return altarSwitch;
    }

    /** 野怪开关（C++ {@code monsterSwitch → CheckWildMonsterBorn}）。 */
    public boolean isMonsterEnabled() {
        return monsterSwitch;
    }

    /** 日志开关。 */
    public boolean isLogEnabled() {
        return logSwitch;
    }

    /** GM 指令开关。 */
    public boolean isGmEnabled() {
        return gmSwitch;
    }

    /** 日志刷新周期（毫秒）。 */
    public int getLogRefreshTime() {
        return logRefreshTime;
    }
}
