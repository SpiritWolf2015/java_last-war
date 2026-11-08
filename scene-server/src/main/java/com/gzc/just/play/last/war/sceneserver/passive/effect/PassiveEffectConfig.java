package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 被动效果对象配置。
 * <p>
 * 对齐 C++ `lPassitiveEffectList[]` 中每个 effect 的参数块（简化版）。
 */
public class PassiveEffectConfig implements InBattlePojo {

    /**
     * 用于复用实例的 effectId（对齐 C++ effectId：同一个 passiveSkill 内多个触发可复用同一个对象）。
     */
    private int effectId;

    private PassiveEffectType type;

    // ==================== 通用参数（千分比） ====================

    /** base：基础值（治疗/伤害/回补基数）。 */
    private int base;

    /** percent：与 para1 相关的比例（千分比）。 */
    private int percentPermille;

    /** targetMaxHpPercent：与 target.MaxHP 相关的比例（千分比）。 */
    private int targetMaxHpPercentPermille;

    /** selfMaxHpPercent：与 self.MaxHP 相关的比例（千分比）。 */
    private int selfMaxHpPercentPermille;

    // ==================== Relive 专用 ====================

    /** 等待时间（ms）。 */
    private int waitMillis;

    /** 回生后 HP：base + hpPercent*maxHp/1000。 */
    private int hpBase;

    private int hpPercentPermille;

    /** 回生后 MP：base + mpPercent*maxMp/1000。 */
    private int mpBase;

    private int mpPercentPermille;

    public int getEffectId() {
        return effectId;
    }

    public void setEffectId(int effectId) {
        this.effectId = effectId;
    }

    public PassiveEffectType getType() {
        return type;
    }

    public void setType(PassiveEffectType type) {
        this.type = type;
    }

    public int getBase() {
        return base;
    }

    public void setBase(int base) {
        this.base = base;
    }

    public int getPercentPermille() {
        return percentPermille;
    }

    public void setPercentPermille(int percentPermille) {
        this.percentPermille = clampPermille(percentPermille);
    }

    public int getTargetMaxHpPercentPermille() {
        return targetMaxHpPercentPermille;
    }

    public void setTargetMaxHpPercentPermille(int targetMaxHpPercentPermille) {
        this.targetMaxHpPercentPermille = clampPermille(targetMaxHpPercentPermille);
    }

    public int getSelfMaxHpPercentPermille() {
        return selfMaxHpPercentPermille;
    }

    public void setSelfMaxHpPercentPermille(int selfMaxHpPercentPermille) {
        this.selfMaxHpPercentPermille = clampPermille(selfMaxHpPercentPermille);
    }

    public int getWaitMillis() {
        return waitMillis;
    }

    public void setWaitMillis(int waitMillis) {
        this.waitMillis = Math.max(0, waitMillis);
    }

    public int getHpBase() {
        return hpBase;
    }

    public void setHpBase(int hpBase) {
        this.hpBase = Math.max(0, hpBase);
    }

    public int getHpPercentPermille() {
        return hpPercentPermille;
    }

    public void setHpPercentPermille(int hpPercentPermille) {
        this.hpPercentPermille = clampPermille(hpPercentPermille);
    }

    public int getMpBase() {
        return mpBase;
    }

    public void setMpBase(int mpBase) {
        this.mpBase = Math.max(0, mpBase);
    }

    public int getMpPercentPermille() {
        return mpPercentPermille;
    }

    public void setMpPercentPermille(int mpPercentPermille) {
        this.mpPercentPermille = clampPermille(mpPercentPermille);
    }

    private static int clampPermille(int v) {
        if (v < 0) {
            return 0;
        }
        if (v > 1000) {
            return 1000;
        }
        return v;
    }
}
