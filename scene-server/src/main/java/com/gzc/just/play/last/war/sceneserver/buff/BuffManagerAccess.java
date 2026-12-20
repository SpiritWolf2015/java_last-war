package com.gzc.just.play.last.war.sceneserver.buff;

import java.util.Collection;

import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 单位 Buff 访问窄接口：让 {@code GameUnit}（{@code InBattlePojo}）依赖抽象而非
 * 具体实现（DIP / 规则 4.1 单向依赖）。
 *
 * <p>仅暴露 {@link GameUnit} 持有方及战斗内调用点需要的方法，不声明四层契约；具体行为由
 * 运行期状态载体 {@link UnitBuffState} 实现，由 {@code BuffManagerFactory} 按单位创建，
 * 避免 pojo 直接持有 service 层类型。
 */
public interface BuffManagerAccess {

    /**
     * 添加 Buff（三参重载，默认路径与测试使用）。
     *
     * @param effectConfig 效果配置
     * @param caster 施法者
     * @param currentTime 当前时间
     * @return 是否添加成功
     */
    boolean addBuff(EffectConfig effectConfig, GameUnit caster, long currentTime);

    /**
     * 添加 Buff（五参重载，技能效果路径携带起始技能单位与来源技能）。
     *
     * @param effectConfig 效果配置
     * @param caster 施法者
     * @param currentTime 当前时间
     * @param startSkillUnit 起始技能单位
     * @param sourceSkill 来源技能
     * @return 是否添加成功
     */
    boolean addBuff(EffectConfig effectConfig, GameUnit caster, long currentTime,
        GameUnit startSkillUnit, Skill sourceSkill);

    /**
     * 移除 Buff（一参重载）。
     *
     * @param buffId buff 实例 ID
     * @return 是否移除成功
     */
    boolean removeBuff(int buffId);

    /**
     * 移除 Buff（两参重载，携带 battle tick 时间源）。
     *
     * @param buffId buff 实例 ID
     * @param currentTime 当前时间
     * @return 是否移除成功
     */
    boolean removeBuff(int buffId, long currentTime);

    /**
     * 心跳更新。
     *
     * @param currentTime 当前时间
     * @param tickSpan 本次心跳跨度（毫秒）
     */
    void heartBeat(long currentTime, int tickSpan);

    /**
     * 净化 / 驱散。
     *
     * @param purifyCfg 净化配置
     * @param currentTime 当前时间
     * @return 被移除的 Buff 数量
     */
    int purify(EffectConfig purifyCfg, long currentTime);

    /**
     * 获取所有 Buff 实例。
     *
     * @return Buff 实例集合
     */
    Collection<BuffInstance> getAllBuffs();

    /**
     * 获取 Buff 总数。
     *
     * @return Buff 总数
     */
    int getTotalBuffCount();

    /**
     * 检查是否拥有指定类型的 Buff。
     *
     * @param buffType buff 类型
     * @return 存在时返回 true
     */
    boolean hasBuffType(BuffType buffType);
}
