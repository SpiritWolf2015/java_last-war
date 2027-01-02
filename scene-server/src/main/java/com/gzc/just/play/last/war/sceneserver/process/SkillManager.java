package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.RangeShapeType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 技能管理器 - 管理单位的所有技能
 *
 * 功能：
 * - 技能的学习和遗忘
 * - 技能的升级
 * - 技能的释放
 * - 冷却管理
 * - 技能查询
 *
 * 对应C++的 SSSkillMgr
 *
 * @author AI编程助手
 * @version 1.0
 * @since 2025-11-22
 */
public class SkillManager implements ProcessService, UnitSkillManagerAccess {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** GameUnit 运行态查询窄接口，由构造期传入。 */
    private final ProcessGameUnitQueryAccess processGameUnitQueryDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(UnitSkillManagerAccess.class);

    private final GameUnit owner;

    /** 进程级单例：技能配置。UnitSkillManagerAccess 是每单位一份（不是进程级单例），由构造时传入。 */
    private final SkillConfigLookup skillConfig;

    private final BattleSkillFactory skillFactory;

    private final Map<Integer, Skill> skills = new HashMap<>(); // skillId -> Skill

    private final List<SkillListener> listeners = new ArrayList<>();

    /**
     * 世界查询：用于 AOE/范围技能在 battle 内扫描单位。
     *
     * 说明：UnitRegistry.registerUnit 会注入（同 battle 隔离）。
     */
    private final java.util.function.Supplier<java.util.Collection<GameUnit>> worldUnitsSupplier;

    private long lastSkillCastTime = 0;

    /** 排队等待当前技能结束后施放的技能 ID（对齐 C++ m_nextSkill），0 表示无排队。 */
    private int nextSkillId = 0;

    /** 排队技能锁定的目标 objGuid（对齐 C++ m_nextSkill 携带的目标），0 表示无目标。 */
    private long nextTargetObjGuid = 0L;

    /**
     * 创建技能管理器
     *
     * @param owner 技能所有者
     * @param worldUnitsSupplier 提供 battle 内单位集合（可为 null）
     * @param skillConfig 本场技能配置表，由调用方提供
     * @param skillFactory 本场技能运行时工厂
     */
    public SkillManager(GameUnit owner,
        java.util.function.Supplier<java.util.Collection<GameUnit>> worldUnitsSupplier,
        SkillConfigLookup skillConfig,
        BattleSkillFactory skillFactory,
        ProcessGameUnitQueryAccess processGameUnitQueryDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.owner = owner;
        this.worldUnitsSupplier = worldUnitsSupplier;
        this.skillConfig = skillConfig;
        this.skillFactory = skillFactory;
    }

    /**
     * 学习技能
     *
     * @param skill 要学习的技能
     */
    public void learnSkill(Skill skill) {
        if (skill == null) {
            LOGGER.warn("Attempted to learn a null skill");
            return;
        }

        int skillId = skill.getSkillId();
        if (skills.containsKey(skillId)) {
            LOGGER.warn("Skill already learned: skillId={}", skillId);
            return;
        }

        skills.put(skillId, skill);
        LOGGER.debug("Learned skill: skillId={}, name={}", skillId, skill.getName());
        notifySkillLearned(skill);
    }

    /**
     * 遗忘技能
     *
     * @param skillId 技能ID
     */
    public void forgetSkill(int skillId) {
        Skill skill = skills.remove(skillId);
        if (skill != null) {
            LOGGER.debug("Forgot skill: skillId={}, name={}", skillId, skill.getName());
            notifySkillForgotten(skill);
        }
    }

    /**
     * 获取技能
     *
     * @param skillId 技能ID
     * @return 技能对象，如果不存在返回null
     */
    public Skill getSkill(int skillId) {
        return skills.get(skillId);
    }

    /**
     * 升级技能
     *
     * @param skillId 技能ID
     * @param levelUp 升级数量
     */
    public void upgradeSkill(int skillId, int levelUp) {
        Skill skill = skills.get(skillId);
        if (skill == null) {
            LOGGER.warn("Skill not found: skillId={}", skillId);
            return;
        }

        int oldLevel = skill.getSkillLevel();
        skill.upgradeSkill(levelUp);
        LOGGER.debug("Upgraded skill skillId={} from level {} to {}", skillId, oldLevel, skill.getSkillLevel());
        notifySkillUpgraded(skill, oldLevel);
    }

    /**
     * 检查是否可以释放技能
     *
     * @param skillId 技能ID
     * @return 如果可以释放，返回true
     */
    public boolean canCastSkill(int skillId) {
        Skill skill = skills.get(skillId);
        if (skill == null) {
            return false;
        }

        long currentTime = resolveNowMillis();
        return skill.canCast(currentTime, processGameUnitQueryDao.queryCurrentMana(owner));

    }

    /**
     * 释放技能
     *
     * @param skillId 技能ID
     * @return 如果成功释放，返回true
     */
    public boolean castSkill(int skillId) {
        Skill skill = skills.get(skillId);
        if (skill == null) {
            LOGGER.warn("Skill not found: skillId={}", skillId);
            return false;
        }

        long currentTime = resolveNowMillis();

        if (!skill.canCast(currentTime, processGameUnitQueryDao.queryCurrentMana(owner))) {

            LOGGER.debug("Cannot cast skill skillId={} - conditions not met", skillId);
            return false;
        }

        // 释放技能
        skill.cast(currentTime);

        this.lastSkillCastTime = currentTime;

        LOGGER.debug("Cast skill: skillId={}, name={}", skillId, skill.getName());
        notifySkillCasted(skill);

        return true;
    }

    /**
     * 重置所有技能冷却
     */
    public void resetAllCooldowns() {
        for (Skill skill : skills.values()) {
            skill.resetCooldown();
        }
        LOGGER.debug("Reset all skill cooldowns");
    }

    /**
     * 重置指定技能的冷却
     *
     * @param skillId 技能ID
     */
    public void resetSkillCooldown(int skillId) {
        Skill skill = skills.get(skillId);
        if (skill != null) {
            skill.resetCooldown();
            LOGGER.debug("Reset skill cooldown: skillId={}", skillId);
        }
    }

    /**
     * 获取技能的剩余冷却时间
     *
     * @param skillId 技能ID
     * @return 剩余冷却时间（毫秒），如果技能不存在或不在冷却，返回0
     */
    public long getSkillCooldown(int skillId) {
        Skill skill = skills.get(skillId);
        if (skill == null) {
            return 0;
        }
        return skill.getRemainingCooldown(resolveNowMillis());

    }

    /**
     * 获取所有已学习的技能
     */
    public Collection<Skill> getAllSkills() {
        return new ArrayList<>(skills.values());
    }

    /**
     * 获取特定类型的技能列表
     *
     * @param skillType 技能类型
     */
    public List<Skill> getSkillsByType(SkillType skillType) {
        List<Skill> result = new ArrayList<>();
        for (Skill skill : skills.values()) {
            if (skill.getSkillType() == skillType) {
                result.add(skill);
            }
        }
        return result;
    }

    /**
     * 获取技能数量
     */
    public int getSkillCount() {
        return skills.size();
    }

    /**
     * 清除所有技能
     */
    public void clearAllSkills() {
        skills.clear();
        LOGGER.debug("Cleared all skills");
    }

    /**
     * 添加技能事件监听器
     */
    public void addListener(SkillListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /**
     * 移除技能事件监听器
     */
    public void removeListener(SkillListener listener) {
        listeners.remove(listener);
    }

    /**
     * battle tick：驱动技能状态机与效果更新。
     */
    public void heartBeat(long currentTime, int tickSpan) {
        if (tickSpan < 0) {
            tickSpan = 0;
        }
        for (Skill skill : skills.values()) {
            if (skill != null && skill.isRunning()) {
                skill.heartBeat(currentTime, tickSpan);
            }
        }
        // 对齐 C++ m_nextSkill（SSAI_Hero.cpp:219-222）：前摇/引导期间排队的技能，等当前技能结束后自动施放。
        if (nextSkillId > 0 && getRunningSkill() == null) {
            GameUnit target = resolveQueuedTarget();
            int queuedSkillId = nextSkillId;
            clearNextSkill();
            startCastSkill(queuedSkillId, target,
                target != null ? (float) processGameUnitQueryDao.queryPosX(target) : (float) getOwnerPosX(),
                target != null ? (float) processGameUnitQueryDao.queryPosY(target) : 0f,
                target != null ? (float) processGameUnitQueryDao.queryPosZ(target) : (float) getOwnerPosZ(),
                currentTime);
        }
    }

    /**
     * 记录排队技能，对齐 C++ {@code m_nextSkill = pSkill}。
     *
     * @param skillId       排队的技能 ID
     * @param targetObjGuid 排队时锁定的目标 objGuid，可为 0
     */
    public void setNextSkill(int skillId, long targetObjGuid) {
        this.nextSkillId = skillId;
        this.nextTargetObjGuid = Math.max(0L, targetObjGuid);
    }

    /**
     * 清空排队技能。
     */
    public void clearNextSkill() {
        this.nextSkillId = 0;
        this.nextTargetObjGuid = 0L;
    }

    /**
     * 取排队中的技能 ID。
     *
     * @return 排队技能 ID；无排队时返回 0
     */
    public int getNextSkillId() {
        return nextSkillId;
    }

    private GameUnit resolveQueuedTarget() {
        if (nextTargetObjGuid <= 0 || owner == null || processGameUnitQueryDao.queryBattleSession(owner) == null) {
            return null;
        }
        return processGameUnitQueryDao.queryBattleSession(owner).getUnit(nextTargetObjGuid);
    }

    private double getOwnerPosX() {
        return owner != null ? processGameUnitQueryDao.queryPosX(owner) : 0.0;
    }

    private double getOwnerPosZ() {
        return owner != null ? processGameUnitQueryDao.queryPosZ(owner) : 0.0;
    }

    /**
     * 对齐 C++ `CSSSkill::OnValueChanged(...)`：攻速变化时回写普攻 release / remaining cooldown。
     */
    public void onOwnerAttackSpeedChanged(int oldAttackSpeed, int newAttackSpeed, long currentTime) {
        if (oldAttackSpeed <= 0 || newAttackSpeed <= 0 || oldAttackSpeed == newAttackSpeed) {
            return;
        }
        for (Skill skill : skills.values()) {
            if (skill != null) {
                skill.onCasterAttackSpeedChanged(oldAttackSpeed, newAttackSpeed, currentTime);
            }
        }
    }

    /**
     * 确保技能已加载（如果未学习则按配置表创建）。
     */
    public Skill ensureSkill(int skillId) {
        if (skillId <= 0) {
            return null;
        }
        Skill existed = skills.get(skillId);
        if (existed != null) {
            return existed;
        }

        com.gzc.just.play.last.war.sceneserver.config.SkillConfig cfg = skillConfig.getSkillConfig(skillId);
        if (cfg == null) {
            return null;
        }

        Skill skill = skillFactory.createSkill(cfg, owner);
        skill.setTargetResolver(new SkillManagerTargetResolver(this));
        learnSkill(skill);
        return skill;
    }

    /**
     * 开始释放技能（使用 Skill 状态机与效果系统）。
     */
    public boolean startCastSkill(int skillId,
        GameUnit target,
        float targetX,
        float targetY,
        float targetZ,
        long currentTime) {
        Skill skill = ensureSkill(skillId);
        if (skill == null || owner == null || processGameUnitQueryDao.queryDead(owner)) {
            return false;
        }

        // 控制类限制：眩晕禁止所有技能；沉默禁止非普攻；致盲禁止普攻；缴械禁止普攻
        if (processGameUnitQueryDao.queryStunned(owner)) {
            return false;
        }
        if (processGameUnitQueryDao.querySilenced(owner) && skill.getSkillType() != SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (processGameUnitQueryDao.queryBlinded(owner) && skill.getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (processGameUnitQueryDao.queryDisarmed(owner) && skill.getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }

        // 对齐 C++ CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:248-266）：请求新技能时先 StopAllSkill()。
        // C++ 在这条施放路径上丢弃 StopAllSkill() 的返回值（只在移动/自动攻击/吸附入口检查），
        // 因此 Java 也 SHALL NOT 因为「有技能不可打断」就拒绝本次施放。
        if (!skill.isRunning()) {
            stopAllSkillExcept(skillId);
        }

        // 核心 canCast（冷却/蓝量/血量/死亡等）
        if (!skill.canCast(currentTime, processGameUnitQueryDao.queryCurrentMana(owner))) {
            return false;
        }

        boolean started = skill.startCast(currentTime, target, targetX, targetY, targetZ);
        if (!started) {
            return false;
        }

        this.lastSkillCastTime = currentTime;

        notifySkillCasted(skill);
        return true;
    }

    /**
     * 对齐 C++ `StopAllSkill + IfMasterMoveAble`：
     * - 先看当前 running 技能是否允许移动；
     * - 不允许时尝试取消；取消失败则拒绝本次移动。
     */
    public boolean tryPrepareForMove() {
        for (Skill s : skills.values()) {
            if (s == null || !s.isRunning()) {
                continue;
            }

            if (s.canMoveWhileRunning()) {
                continue;
            }

            if (!s.tryCancelForMove()) {
                return false;
            }
        }
        return true;
    }

    private boolean isAnySkillRunning() {
        return getRunningSkill() != null;
    }

    private long resolveNowMillis() {
        BattleIdentityAccess identity = owner != null ? processGameUnitQueryDao.queryBattleSession(owner) : null;
        long battleNow = identity != null ? identity.getCurrentBattleTimeMillis() : 0L;
        return battleNow > 0L ? battleNow : System.currentTimeMillis();
    }

    public Skill getRunningSkill() {
        for (Skill s : skills.values()) {
            if (s != null && s.isRunning()) {
                return s;
            }
        }
        return null;
    }

    /**
     * 对齐 C++ {@code StopAllSkill()}（SSAI_Hero.cpp:263）：打断除指定技能外的所有 running 技能。
     *
     * <p>打断逐个走 {@link Skill#interrupt()}，是否可打断由技能配置与状态决定；
     * 仍有技能处于 running 说明它不可打断，本次返回 false，调用方 SHALL 放弃本次施放。</p>
     *
     * @param exceptSkillId 本次要施放的技能 ID，不打断它自身
     * @return 全部可打断（或没有其它 running 技能）时返回 true；存在不可打断技能时返回 false
     */
    public boolean stopAllSkillExcept(int exceptSkillId) {
        boolean allStopped = true;
        for (Skill s : skills.values()) {
            if (s == null || !s.isRunning() || s.getSkillId() == exceptSkillId) {
                continue;
            }
            s.interrupt();
            if (!s.isInterrupted()) {
                LOGGER.debug("Skill {} is not interruptible, reject casting skillId={}",
                    s.getSkillId(), exceptSkillId);
                allStopped = false;
                continue;
            }
            // 对齐 C++ StopAllSkill() 的同步语义：置位后立即收尾，不等下一次心跳。
            s.forceEnd();
        }
        return allStopped;
    }

    /**
     * 判断当前是否有「别的」技能在运行（与入参技能 ID 不同）。
     *
     * <p>仅用于诊断日志，SHALL NOT 作为拒绝施放的条件——C++ 的拒绝条件是同名技能在运行
     * （{@code CSSAI_Hero::AskUseSkill}，SSAI_Hero.cpp:213-218），见 {@link #hasSameRunningSkill(int)}。</p>
     *
     * @param skillId 本次请求的技能 ID
     * @return 存在与入参不同 ID 的 running 技能时返回 true
     */
    public boolean hasOtherRunningSkill(int skillId) {
        Skill runningSkill = getRunningSkill();
        return runningSkill != null && runningSkill.getSkillId() != skillId;
    }

    /**
     * 判断与入参「同 ID」的技能是否正在运行，对齐 C++ 的唯一拒绝条件
     * （{@code m_pNowSkill->cpsCfg->un32SkillID == pSkill->cpsCfg->un32SkillID}，SSAI_Hero.cpp:213-218）。
     *
     * @param skillId 本次请求的技能 ID
     * @return 同 ID 技能正在运行时返回 true
     */
    public boolean hasSameRunningSkill(int skillId) {
        Skill runningSkill = getRunningSkill();
        return runningSkill != null && runningSkill.getSkillId() == skillId;
    }

    java.util.List<GameUnit> resolveTargetsForSkill(Skill skill) {

        if (skill == null || owner == null) {
            return java.util.Collections.emptyList();
        }

        com.gzc.just.play.last.war.sceneserver.config.SkillConfig cfg = skill.getConfig();
        if (cfg == null) {
            return java.util.Collections.emptyList();
        }

        // Range：允许 effectConfig 自带 range/maxTargets 触发 AOE，不强依赖 SkillConfig.isAOE()
        double extraRange = 0;
        int extraMaxTargets = 1;

        // 对齐 C++：范围形状由配置决定；这里选择“第一个声明了 shape 的 EffectConfig”作为本次 AOE 判定形状。
        RangeShapeType shapeType = null;
        float shapePar1 = 0f;
        float shapePar2 = 0f;

        for (EffectConfig ec : cfg.getEffects()) {
            if (ec == null) {
                continue;
            }
            extraRange = Math.max(extraRange, ec.getRange());
            extraMaxTargets = Math.max(extraMaxTargets, Math.max(1, ec.getMaxTargets()));

            if (shapeType == null && ec.getRangeShapeType() != null) {
                shapeType = ec.getRangeShapeType();
                shapePar1 = ec.getRangePar1();
                shapePar2 = ec.getRangePar2();
            }
        }
        for (EffectConfig ec : cfg.getIntervalEffects()) {
            if (ec == null) {
                continue;
            }
            extraRange = Math.max(extraRange, ec.getRange());
            extraMaxTargets = Math.max(extraMaxTargets, Math.max(1, ec.getMaxTargets()));

            if (shapeType == null && ec.getRangeShapeType() != null) {
                shapeType = ec.getRangeShapeType();
                shapePar1 = ec.getRangePar1();
                shapePar2 = ec.getRangePar2();
            }
        }

        if (shapeType == null) {
            shapeType = RangeShapeType.CIRCLE;
        }

        int max = Math.max(1, Math.max(cfg.getMaxTargets(), extraMaxTargets));
        if (max <= 1) {
            // 非 AOE：交给 Skill 默认逻辑即可（primary target 已由 Skill 自己处理）
            return java.util.Collections.emptyList();
        }

        java.util.Collection<GameUnit> all = (worldUnitsSupplier != null) ? worldUnitsSupplier.get() : null;
        if (all == null || all.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        GameUnit caster = skill.getCaster();
        if (caster == null) {
            return java.util.Collections.emptyList();
        }

        double centerX;
        double centerZ;
        GameUnit primary = skill.getTarget();
        if (primary != null) {
            centerX = processGameUnitQueryDao.queryPosX(primary);
            centerZ = processGameUnitQueryDao.queryPosZ(primary);
        } else {
            centerX = skill.getTargetX();
            centerZ = skill.getTargetZ();
        }

        double radius = Math.max(cfg.getEffectRange(), extraRange);
        if (shapeType == RangeShapeType.CIRCLE && shapePar1 > 0f) {
            radius = shapePar1;
        }
        if (radius <= 0) {
            radius = cfg.getCastRange();
        }
        if (radius <= 0) {
            return java.util.Collections.emptyList();
        }

        BattleMathService math = skillFactory.accessFallback().battleMathService();
        GameObjectService objects = skillFactory.accessFallback().gameObjectService();
        Vector3 shapeDir = math.normalizeXZ(objects.getDirection(caster));
        if (shapeDir == null) {
            shapeDir = battleValueFactoryAccess.vector3(1, 0, 0);
        }

        java.util.ArrayList<TargetWithDist> tmp = new java.util.ArrayList<>();
        for (GameUnit u : all) {
            if (u == null || processGameUnitQueryDao.queryDead(u)) {
                continue;
            }

            if (!isTargetAllowedByConfig(cfg, caster, u)) {
                continue;
            }

            double dx = processGameUnitQueryDao.queryPosX(u) - centerX;
            double dz = processGameUnitQueryDao.queryPosZ(u) - centerZ;
            double d2 = dx * dx + dz * dz;

            boolean in;
            if (shapeType == RangeShapeType.RECTANGLE) {
                double length = Math.max(0.0, (double) shapePar1);
                double width = Math.max(0.0, (double) shapePar2);
                in = math.isInRect(processGameUnitQueryDao.queryPosX(u), processGameUnitQueryDao.queryPosZ(u), centerX,
                    centerZ, length, width, shapeDir);
            } else if (shapeType == RangeShapeType.SECTOR) {
                double r = Math.max(0.0, (shapePar1 > 0f) ? (double) shapePar1 : radius);
                double fullAngle = Math.max(0.0, (double) shapePar2);
                if (fullAngle > (Math.PI * 2.0 + 1e-6)) {
                    fullAngle = Math.toRadians(fullAngle);
                }
                double halfTheta = fullAngle * 0.5;
                in = math.isInCircularSector(processGameUnitQueryDao.queryPosX(u), processGameUnitQueryDao.queryPosZ(u),
                    centerX, centerZ, halfTheta, r,
                    shapeDir);
            } else {
                in = math.isInCircle(processGameUnitQueryDao.queryPosX(u), processGameUnitQueryDao.queryPosZ(u),
                    centerX,
                    centerZ, radius);
            }

            if (in) {
                tmp.add(new TargetWithDist(u, d2));
            }

        }

        // 按距离排序（近的优先）
        tmp.sort(new TargetWithDistComparator());

        java.util.ArrayList<GameUnit> result = new java.util.ArrayList<>(Math.min(max, tmp.size()));

        // 保证 primary 优先
        if (primary != null && !processGameUnitQueryDao.queryDead(primary)
            && isTargetAllowedByConfig(cfg, caster, primary)) {
            result.add(primary);
        }

        for (TargetWithDist twd : tmp) {
            if (result.size() >= max) {
                break;
            }
            if (twd.unit == null) {
                continue;
            }
            if (primary != null && twd.unit.getObjectId() == processGameUnitQueryDao.queryObjectId(primary)) {
                continue;
            }
            result.add(twd.unit);
        }

        return result;
    }

    private boolean isTargetAllowedByConfig(com.gzc.just.play.last.war.sceneserver.config.SkillConfig cfg,
        GameUnit caster,
        GameUnit target) {
        if (cfg == null) {
            return false;
        }
        return cfg.isTargetAllowed(caster, target);
    }

    /**
     * 获取所有冷却的技能
     */
    public List<Skill> getSkillsInCooldown() {
        List<Skill> result = new ArrayList<>();
        long currentTime = resolveNowMillis();
        for (Skill skill : skills.values()) {

            if (skill.isInCooldown(currentTime)) {
                result.add(skill);
            }
        }
        return result;
    }

    /**
     * 获取最后一次释放技能的时间
     */
    public long getLastSkillCastTime() {
        return lastSkillCastTime;
    }

    /**
     * 获取上一个释放的技能
     */
    public Skill getLastCastedSkill() {
        Skill lastSkill = null;
        long lastTime = 0;

        for (Skill skill : skills.values()) {
            if (skill.getLastCastTime() > lastTime) {
                lastTime = skill.getLastCastTime();
                lastSkill = skill;
            }
        }

        return lastSkill;
    }

    /**
     * 获取技能摘要信息
     */
    public String getSkillsSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("技能列表:\n");

        long nowMillis = resolveNowMillis();
        for (Skill skill : getAllSkills()) {
            long cooldown = skill.getRemainingCooldown(nowMillis);
            sb.append(String.format("  - 等级%d %s (冷却: %dms, 魔力: %d)\n",

                skill.getSkillLevel(),
                skill.getName(),
                cooldown,
                skill.getManaCost()));
        }

        if (skills.isEmpty()) {
            sb.append("  (无技能)");
        }

        return sb.toString();
    }

    /**
     * 技能事件通知
     */
    private void notifySkillLearned(Skill skill) {
        for (SkillListener listener : listeners) {
            try {
                listener.onSkillLearned(skill);
            } catch (Exception e) {
                LOGGER.error("Exception in skill-learn listener", e);
            }
        }
    }

    private void notifySkillForgotten(Skill skill) {
        for (SkillListener listener : listeners) {
            try {
                listener.onSkillForgotten(skill);
            } catch (Exception e) {
                LOGGER.error("Exception in skill-forget listener", e);
            }
        }
    }

    private void notifySkillUpgraded(Skill skill, int oldLevel) {
        for (SkillListener listener : listeners) {
            try {
                listener.onSkillUpgraded(skill, oldLevel);
            } catch (Exception e) {
                LOGGER.error("Exception in skill-upgrade listener", e);
            }
        }
    }

    private void notifySkillCasted(Skill skill) {
        for (SkillListener listener : listeners) {

            try {
                listener.onSkillCasted(skill);
            } catch (Exception e) {
                LOGGER.error("Exception in skill-cast listener", e);
            }
        }
    }
}
