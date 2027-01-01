package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.DamageResultWriteDao;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;

/**
 * 伤害结果的兼容别名与调试展示服务。
 *
 * <p>{@link DamageResult} 是纯数据载体，其历史别名访问器与格式化展示按贫血化判据落在服务层。
 */
public class DamageResultService implements InBattleService {

    /** 伤害结果 pojo 的 dao 具名写入入口，由编译期图注入。 */
    private final DamageResultWriteDao damageResultWriteDao;

    /** 由编译期图构造，持有注入依赖。 */
    @Inject
    public DamageResultService(DamageResultWriteDao damageResultWriteDao) {
        this.damageResultWriteDao = damageResultWriteDao;
    }
    /**
     * 攻击者 ID，等价于 {@code attackerGuid}。
     *
     * @param result 伤害结果
     * @return 攻击者对象 GUID
     */
    public long getAttackerId(DamageResult result) {
        return result.getAttackerGuid();
    }

    /**
     * 防御者 ID，等价于 {@code targetGuid}。
     *
     * @param result 伤害结果
     * @return 防御者对象 GUID
     */
    public long getDefenderId(DamageResult result) {
        return result.getTargetGuid();
    }

    /**
     * 发生时间戳，等价于 {@code occurTime}。
     *
     * @param result 伤害结果
     * @return 发生时间戳（毫秒）
     */
    public long getTimestamp(DamageResult result) {
        return result.getOccurTime();
    }

    /**
     * 设置发生时间戳，等价于写 {@code occurTime}。
     *
     * @param result 伤害结果
     * @param timestamp 发生时间戳（毫秒）
     */
    public void setTimestamp(DamageResult result, long timestamp) {
        damageResultWriteDao.setOccurTime(result, timestamp);
    }

    /**
     * 调试展示串，格式与原 {@code DamageResult.toString()} 保持一致。
     *
     * @param result 伤害结果
     * @return 含全部关键字段的展示串
     */
    public String toDebugString(DamageResult result) {
        String typeName = result.getDamageType() != null ? result.getDamageType().getName() : "";
        return String.format(
            "DamageResult{attacker=%d, defender=%d, base=%d, bonus=%d, defense=%d, final=%d, "
                + "type=%s, crit=%b, dodged=%b, lethal=%b, resisted=%b, time=%d, reason=%s}",
            result.getAttackerGuid(),
            result.getTargetGuid(),
            result.getBaseDamage(),
            result.getDamageAfterBonus(),
            result.getDamageAfterDefense(),
            result.getFinalDamage(),
            typeName,
            result.isCritical(),
            result.isDodged(),
            result.isLethal(),
            result.isResisted(),
            result.getOccurTime(),
            result.getDamageReason());
    }
}
