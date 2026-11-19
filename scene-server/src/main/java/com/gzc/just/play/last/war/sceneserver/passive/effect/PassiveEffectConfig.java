package com.gzc.just.play.last.war.sceneserver.passive.effect;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 被动效果对象配置。
 * <p>
 * 对齐 C++ `lPassitiveEffectList[]` 中每个 effect 的参数块（简化版）。
 * 千分比 / 非负约束见 {@link PassiveEffectConfigService}。
 */
@Getter
@Setter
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

}
