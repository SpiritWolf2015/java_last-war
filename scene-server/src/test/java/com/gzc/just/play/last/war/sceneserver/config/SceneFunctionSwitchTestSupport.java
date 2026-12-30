package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/** 功能开关的单测夹具：构造六字段全开的实例，等价于 CS 下发一条六字段全 1 的开关消息。 */
public final class SceneFunctionSwitchTestSupport {

    private SceneFunctionSwitchTestSupport() {
    }

    /** 构造六字段全开的实例，供直接 new BattleSpawnSystem 的历史测试保持「CS 已下发开关」前提。 */
    public static SceneFunctionSwitchManager allEnabled() {
        SceneFunctionSwitchManager manager = new SceneFunctionSwitchManager();
        CSToSS.SSGameFuncSwitch msg = CSToSS.SSGameFuncSwitch.newBuilder()
            .setLogWitch(1)
            .setGmWitch(1)
            .setSolderwitch(1)
            .setMonsterwitch(1)
            .setAltarsolderwitch(1)
            .setLogrefshtime(120000)
            .build();
        manager.update(msg);
        return manager;
    }
}
