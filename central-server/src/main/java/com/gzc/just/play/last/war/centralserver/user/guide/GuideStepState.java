package com.gzc.just.play.last.war.centralserver.user.guide;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 单个玩家的新手教学进度（移植 C++ {@code SUserGuideSteps}，
 * {@code CentralServer/CSBattleMgr/CSUserDBDataStruct.h:333-399}）。
 *
 * <p>{@code csContinueGuide} 为逗号分隔的已完成任务 id、{@code ok} 表示教学整体结束；
 * {@code changed} 对齐 C++ {@code bIsChange}，只有被标脏的进度串 SHALL 写回持久化。
 * 带逻辑的方法 SHALL 全部落在 {@link GuideStepDao} 的具名入口内。</p>
 */
@Getter
@Setter
public class GuideStepState implements ProcessPojo {

    private String csContinueGuide = "";

    private boolean changed;
}
