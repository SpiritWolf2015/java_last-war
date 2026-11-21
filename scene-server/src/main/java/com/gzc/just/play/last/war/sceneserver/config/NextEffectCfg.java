package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.List;

/**
 * 下一段效果配置（对齐 C++ `SSNextSkillEffectCfg`：effectId + delay + dependedArr）。

 * <p>
 * 注意：C++ 的 delay/dependedArr 是“链路配置”（存储在 `asSkillModelList` 的条目上），
 * 不一定等价于效果模型自身的固定字段；因此 Java 侧需要能在链式展开时携带这份信息。
 */
public final class NextEffectCfg {
    int effectId;

    /** 该效果在本次链路中的延迟（ms）。 */
    int delayMs;

    /**
     * 对齐 C++ `n32DependedArr`：本效果是“被依赖者”，列表里是“依赖者 effectId”。
     * <p>
     * 语义：当本效果结束时，需要强制停止列表中匹配到的依赖者效果实例。
     */
    List<Integer> dependedArr;

    public NextEffectCfg() {
        this.dependedArr = new ArrayList<>();
    }

    public NextEffectCfg(int effectId, int delayMs, List<Integer> dependedArr) {
        this.effectId = effectId;
        this.delayMs = delayMs;
        this.dependedArr = dependedArr != null ? dependedArr : new ArrayList<>();
    }

    public int getEffectId() {
        return effectId;
    }

    public void setEffectId(int effectId) {
        this.effectId = effectId;
    }

    public int getDelayMs() {
        return delayMs;
    }

    public void setDelayMs(int delayMs) {
        this.delayMs = delayMs;
    }

    public List<Integer> getDependedArr() {
        return dependedArr;
    }

    public void setDependedArr(List<Integer> dependedArr) {
        this.dependedArr = dependedArr != null ? dependedArr : new ArrayList<>();
    }

    public boolean hasDepended(int effectId) {
        return effectId > 0 && dependedArr != null && dependedArr.contains(effectId);
    }
}
