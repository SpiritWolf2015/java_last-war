package com.gzc.just.play.last.war.centralserver.config.cs;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 引导战结束奖励配置（移植 C++ {@code CSGuideAward}，
 * {@code CommonCPlus/Include/FBAll_Const.h:3578-3590}）。
 *
 * <p>字段与 {@code CS_Award.xml} 的 {@code info} 子节点一一对应；
 * 带逻辑的方法 SHALL 全部落在 {@link GuideAwardCfgManager} 与结算服务内。</p>
 */
@Getter
@Setter
public class GuideAwardCfg implements ProcessPojo {

    private int taskId;

    private int gold;

    private int diamond;

    private int heroid;

    private int runeid;

    private int skinid;

    private int exp;
}
