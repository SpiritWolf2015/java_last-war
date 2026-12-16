package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位表：本场战斗唯一的单位实体表，以 objGuid 为主键持有实体引用。
 *
 * <p>容器为普通 {@code HashMap}，只由 battle owner 虚拟线程串行读写，SHALL NOT 加锁或改用
 * 并发容器；跨线程 SHALL 只经 command 通道投递主键。表 SHALL NOT 按容量或空闲时间淘汰实体，
 * 生命周期随战斗创建与整表清空。
 *
 * <p>对外只给只读视图与以主键定位的具名更新方法，SHALL NOT 交出可写容器视图。
 */
@BattleScope
public class UnitTable implements InBattleDao {
    @Inject
    public UnitTable() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(UnitTable.class);

    /** objGuid -> 单位实体引用；数据源内唯一持有者。 */
    private final Map<Long, GameUnit> units = new HashMap<>();

    /**
     * 以主键注册单位；撞号 SHALL 拒绝并保留既有实体。
     *
     * @param unit 待注册单位
     * @return 注册成功返回 true；主键非法或撞号返回 false
     */
    public boolean register(GameUnit unit) {
        if (unit == null || unit.getObjectId() <= 0) {
            return false;
        }
        long id = unit.getObjectId();
        GameUnit previous = units.putIfAbsent(id, unit);
        if (previous != null) {
            LOGGER.error("duplicate unit id rejected, id={}", id);
            return false;
        }
        return true;
    }

    /**
     * 以主键注销单位。
     *
     * @param id 单位主键
     * @return 被移除的实体，不存在时返回 null
     */
    public GameUnit unregister(long id) {
        if (id <= 0) {
            return null;
        }
        return units.remove(id);
    }

    /**
     * 按主键查询只读视图。
     *
     * @param id 单位主键
     * @return 生命态只读视图，不存在时返回 null
     */
    public UnitVitalsView find(long id) {
        if (id <= 0) {
            return null;
        }
        return units.get(id);
    }

    /**
     * 判断主键是否已登记到本表，供具名更新入口在实体尚未接入数据源时回退。
     *
     * @param id 单位主键
     * @return 已登记返回 true
     */
    public boolean contains(long id) {
        return units.containsKey(id);
    }

    /**
     * 按主键取单位实体引用，供同层 dao / 查询实现委托使用，SHALL NOT 作为门面对外出口。
     *
     * @param id 单位主键
     * @return 单位实体，不存在时返回 null
     */
    public GameUnit getUnit(long id) {
        return id <= 0 ? null : units.get(id);
    }

    /**
     * 全量单位实体只读视图，元素是同一实体实例。
     *
     * @return 不可修改的单位集合
     */
    public Collection<GameUnit> allUnits() {
        return Collections.unmodifiableCollection(new ArrayList<>(units.values()));
    }

    /**
     * 返回本表登记的实体数量。
     *
     * @return 实体数量
     */
    public int unitCount() {
        return units.size();
    }

    /**
     * 返回主键集合快照，供调用方在遍历期间不受表变更影响。
     *
     * @return 主键集合副本
     */
    public Set<Long> snapshotIds() {
        return new HashSet<>(units.keySet());
    }

    /**
     * 返回按主键索引的只读 Map 视图，消除既有可写容器视图泄漏。
     *
     * @return 不可修改的主键到实体引用映射
     */
    public Map<Long, GameUnit> asMap() {
        return Collections.unmodifiableMap(units);
    }

    /**
     * 具名更新 currentTargetObjGuid。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCurrentTargetObjGuid(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentTargetObjGuid(value);
    }

    /**
     * 全量只读遍历视图；元素是同一实体实例，SHALL NOT 为字段快照。
     *
     * @return 不可修改的只读视图集合
     */
    public Collection<UnitVitalsView> allOf() {
        return Collections.unmodifiableCollection(new ArrayList<UnitVitalsView>(units.values()));
    }

    /**
     * 具名更新：以主键定位并修改生命态内聚字段组。
     *
     * @param id 单位主键
     * @param currentHealth 当前生命值
     * @param currentMana 当前魔力值
     */
    public void updateVitals(long id, int currentHealth, int currentMana) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentHealth(currentHealth);
        unit.setCurrentMana(currentMana);
    }

    /**
     * 具名更新 alive。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateAlive(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setAlive(value);
    }

    /**
     * 具名更新 armorPenetration。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateArmorPenetration(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setArmorPenetration(value);
    }

    /**
     * 具名更新 armorPenetrationPercentPermille。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateArmorPenetrationPercentPermille(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setArmorPenetrationPercentPermille(value);
    }

    /**
     * 具名更新 attack。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateAttack(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setAttack(value);
    }

    /**
     * 具名更新 attackDist。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateAttackDist(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setAttackDist(value);
    }

    /**
     * 具名更新 attackSpeed。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateAttackSpeed(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setAttackSpeed(value);
    }

    /**
     * 具名更新 blinded。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateBlinded(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setBlinded(value);
    }

    /**
     * 具名更新 cooldownReducePermille。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCooldownReducePermille(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCooldownReducePermille(value);
    }

    /**
     * 具名更新 critDamage。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCritDamage(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCritDamage(value);
    }

    /**
     * 具名更新 critRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCritRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCritRate(value);
    }

    /**
     * 具名更新 criticalRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCriticalRate(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCriticalRate(value);
    }

    /**
     * 具名更新 currentAttackerObjGuid。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCurrentAttackerObjGuid(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentAttackerObjGuid(value);
    }

    /**
     * 具名更新 currentEnemyObjGuid。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCurrentEnemyObjGuid(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentEnemyObjGuid(value);
    }

    /**
     * 具名更新 currentHealth。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCurrentHealth(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentHealth(value);
    }

    /**
     * 具名更新 currentMana。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateCurrentMana(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentMana(value);
    }

    /**
     * 具名更新 damageReduceRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDamageReduceRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDamageReduceRate(value);
    }

    /**
     * 具名更新 dead。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDead(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDead(value);
    }

    /**
     * 具名更新 deathCount。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDeathCount(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDeathCount(value);
    }

    /**
     * 具名更新 deathTime。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDeathTime(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDeathTime(value);
    }

    /**
     * 具名更新 defense。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDefense(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDefense(value);
    }

    /**
     * 具名更新 disarmed。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDisarmed(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDisarmed(value);
    }

    /**
     * 具名更新 dodgeRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateDodgeRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setDodgeRate(value);
    }

    /**
     * 具名更新 healthRecoverAccumulator。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateHealthRecoverAccumulator(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setHealthRecoverAccumulator(value);
    }

    /**
     * 具名更新 healthRecoverDelay。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateHealthRecoverDelay(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setHealthRecoverDelay(value);
    }

    /**
     * 具名更新 healthRecoverRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateHealthRecoverRate(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setHealthRecoverRate(value);
    }

    /**
     * 具名更新 hurtRecordPos。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateHurtRecordPos(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setHurtRecordPos(value);
    }

    /**
     * 具名更新 killCount。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateKillCount(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setKillCount(value);
    }

    /**
     * 具名更新 lastDamageTakenTimeMillis。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastDamageTakenTimeMillis(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastDamageTakenTimeMillis(value);
    }

    /**
     * 具名更新 lastHealthRecoverTime。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastHealthRecoverTime(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastHealthRecoverTime(value);
    }

    /**
     * 具名更新 lastHpChangeReason。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastHpChangeReason(long id, GSToGC.HPMPChangeReason value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastHpChangeReason(value);
    }

    /**
     * 具名更新 lastManaConsumeTimeMillis。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastManaConsumeTimeMillis(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastManaConsumeTimeMillis(value);
    }

    /**
     * 具名更新 lastManaRecoverTime。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastManaRecoverTime(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastManaRecoverTime(value);
    }

    /**
     * 具名更新 lastMpChangeReason。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLastMpChangeReason(long id, GSToGC.HPMPChangeReason value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLastMpChangeReason(value);
    }

    /**
     * 具名更新 lifeSteal。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLifeSteal(long id, float value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLifeSteal(value);
    }

    /**
     * 具名更新 lockedTargetObjGuid。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateLockedTargetObjGuid(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setLockedTargetObjGuid(value);
    }

    /**
     * 具名更新 magicAttack。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicAttack(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicAttack(value);
    }

    /**
     * 具名更新 magicDamageReduceNum。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicDamageReduceNum(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicDamageReduceNum(value);
    }

    /**
     * 具名更新 magicDamageReduceRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicDamageReduceRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicDamageReduceRate(value);
    }

    /**
     * 具名更新 magicDefense。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicDefense(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicDefense(value);
    }

    /**
     * 具名更新 magicPenetration。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicPenetration(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicPenetration(value);
    }

    /**
     * 具名更新 magicPenetrationPercentPermille。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMagicPenetrationPercentPermille(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMagicPenetrationPercentPermille(value);
    }

    /**
     * 具名更新 manaRecoverAccumulator。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateManaRecoverAccumulator(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setManaRecoverAccumulator(value);
    }

    /**
     * 具名更新 manaRecoverDelay。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateManaRecoverDelay(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setManaRecoverDelay(value);
    }

    /**
     * 具名更新 manaRecoverRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateManaRecoverRate(long id, double value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setManaRecoverRate(value);
    }

    /**
     * 具名更新 maxHealth。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMaxHealth(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMaxHealth(value);
    }

    /**
     * 具名更新 maxMana。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateMaxMana(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setMaxMana(value);
    }

    /**
     * 具名更新 personalCp。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updatePersonalCp(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setPersonalCp(value);
    }

    /**
     * 具名更新 physicalAttack。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updatePhysicalAttack(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setPhysicalAttack(value);
    }

    /**
     * 具名更新 physicalDamageReduceNum。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updatePhysicalDamageReduceNum(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setPhysicalDamageReduceNum(value);
    }

    /**
     * 具名更新 physicalDamageReduceRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updatePhysicalDamageReduceRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setPhysicalDamageReduceRate(value);
    }

    /**
     * 具名更新 physicalDefense。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updatePhysicalDefense(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setPhysicalDefense(value);
    }

    /**
     * 具名更新 reliveEndTimeMillis。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateReliveEndTimeMillis(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setReliveEndTimeMillis(value);
    }

    /**
     * 具名更新 reliving。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateReliving(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setReliving(value);
    }

    /**
     * 具名更新 rooted。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateRooted(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setRooted(value);
    }

    /**
     * 具名更新 shieldExpireTimeMillis。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateShieldExpireTimeMillis(long id, long value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setShieldExpireTimeMillis(value);
    }

    /**
     * 具名更新 shieldValue。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateShieldValue(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setShieldValue(value);
    }

    /**
     * 具名更新 silenced。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateSilenced(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setSilenced(value);
    }

    /**
     * 具名更新 skillSyncState。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateSkillSyncState(long id, SkillState value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setSkillSyncState(value);
    }

    /**
     * 具名更新 spellVamp。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateSpellVamp(long id, float value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setSpellVamp(value);
    }

    /**
     * 具名更新 stunned。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateStunned(long id, boolean value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setStunned(value);
    }

    /**
     * 具名更新 teamCp。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateTeamCp(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setTeamCp(value);
    }

    /**
     * 具名更新 totalDamageReceived。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateTotalDamageReceived(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setTotalDamageReceived(value);
    }

    /**
     * 具名更新 trueDamageReduceNum。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateTrueDamageReduceNum(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setTrueDamageReduceNum(value);
    }

    /**
     * 具名更新 trueDamageReduceRate。
     *
     * @param id 单位主键
     * @param value 新值
     */
    public void updateTrueDamageReduceRate(long id, int value) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setTrueDamageReduceRate(value);
    }

    /** 清空本场全部单位实体，由战斗生命周期协调器在既有清理点调用。 */
    public void clear() {
        units.clear();
    }
}
