package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 对齐 C++ `ChangeFPInAbsorb`：吸附时的属性加成条目。
 * <p>
 * 每条对应 C++ `SNPCCfg.n32AbsorbAttriChange[i]`（固定值）+ `n32ConsumePer[i]`（百分比千分比）。
 */
public final class AbsorbFpEntry {
    public int effectCate;   // EEffectCate 索引

    public int changeNum;    // 固定值加减（n32AbsorbAttriChange）

    public int percent;      // 百分比千分比（n32ConsumePer）
}
