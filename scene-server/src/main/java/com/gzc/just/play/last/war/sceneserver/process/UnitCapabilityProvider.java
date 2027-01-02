package com.gzc.just.play.last.war.sceneserver.process;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BuffManagerFactory;
import com.gzc.just.play.last.war.sceneserver.battle.world.BundleUnitContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

/**
 * 战斗能力域提供者：本场战斗一份，承接从单位数据载体迁出的每单位能力域运行态。
 *
 * <p>落点对照 {@code BattleSession拆分开发规则.md} 4.1 的 service 层；scope 为 in-battle，
 * owner 为 {@code BattleActorRuntime} 单虚拟线程，状态用普通 HashMap，SHALL NOT 加锁 / volatile /
 * 原子类 / 并发容器。单位数据载体 SHALL NOT 保存本类实例或能力域窄接口字段。
 */
@BattleScope
public class UnitCapabilityProvider implements ProcessService, UnitCapabilityProviderAccess {

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    @Inject
    public UnitCapabilityProvider(ProcessGameUnitQueryDao processGameUnitQueryDao) {
        this.processGameUnitQueryDao = processGameUnitQueryDao;
    }

    private final Map<Long, MoveHolder> moveHolders = new HashMap<>();

    private final Map<Long, BuffManagerAccess> buffManagers = new HashMap<>();

    private final Map<Long, AiBehaviorAccess> aiControllers = new HashMap<>();

    private BundleUnitContextAccess bundle;

    /** 本场增益状态载体工厂，由装配期绑定（晚于本提供者与效果工厂构造）。 */
    private BuffManagerFactory buffManagerFactory;

    /** 装配期绑定本场战斗的能力域集合（bundle 晚于本提供者构造）。 */
    public void bindBundle(BundleUnitContextAccess bundle) {
        this.bundle = bundle;
    }

    /** 装配期绑定本场增益状态载体工厂，standalone 未绑定时 getBuffManager 返回 null。 */
    public void bindBuffManagerFactory(BuffManagerFactory buffManagerFactory) {
        this.buffManagerFactory = buffManagerFactory;
    }

    /** 写入 FORCE 位移持有者回调，按单位 objGuid 归属本场战斗。 */
    public void setMoveHolder(GameUnit unit, MoveHolder holder) {
        if (unit != null) {
            moveHolders.put(processGameUnitQueryDao.queryObjectId(unit), holder);
        }
    }

    /** 读取单位 BUFF 管理器，首次取用时经本场增益状态载体工厂懒创建。 */
    public BuffManagerAccess getBuffManager(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BuffManagerAccess manager = buffManagers.get(processGameUnitQueryDao.queryObjectId(unit));
        if (manager == null) {
            if (buffManagerFactory == null) {
                return null;
            }
            manager = buffManagerFactory.create(unit);
            buffManagers.put(processGameUnitQueryDao.queryObjectId(unit), manager);
        }
        return manager;
    }

    /** 读取通用 NPC AI 句柄。 */
    public AiBehaviorAccess getAiController(GameUnit unit) {
        return unit == null ? null : aiControllers.get(processGameUnitQueryDao.queryObjectId(unit));
    }

    /** 写入通用 NPC AI 句柄。 */
    public void setAiController(GameUnit unit, AiBehaviorAccess controller) {
        if (unit != null) {
            aiControllers.put(processGameUnitQueryDao.queryObjectId(unit), controller);
        }
    }

    /** 单位生命周期能力：由本场 bundle 承担，standalone 时返回 null。 */
    public BattleLifecycleAccess getLifecycle(GameUnit unit) {
        return bundle != null ? bundle : (unit == null ? null : processGameUnitQueryDao.queryBattleSession(unit));
    }

    /** 出站广播能力：由本场 bundle 承担，standalone 时返回 null。 */
    public BattleOutboundGateway getOutbound(GameUnit unit) {
        return bundle != null ? bundle : (unit == null ? null : processGameUnitQueryDao.queryBattleSession(unit));
    }

    /** 读取 FORCE 位移持有者回调；未设置时返回 null，与迁出前语义一致。 */
    public MoveHolder getMoveHolder(GameUnit unit) {
        return unit == null ? null : moveHolders.get(processGameUnitQueryDao.queryObjectId(unit));
    }

    /** 读取本场单位表（dao 层变更入口），standalone 单位回退到其战斗上下文。 */
    public UnitTable getUnitTable(GameUnit unit) {
        if (bundle != null) {
            return bundle.getUnitTable();
        }
        return unit == null || processGameUnitQueryDao.queryBattleSession(unit) == null ? null
            : processGameUnitQueryDao.queryBattleSession(unit).getUnitTable();
    }
}
