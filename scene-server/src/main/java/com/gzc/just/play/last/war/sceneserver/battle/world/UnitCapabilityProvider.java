package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;

/**
 * 战斗能力域提供者：本场战斗一份，承接从单位数据载体迁出的每单位能力域运行态。
 *
 * <p>落点对照 {@code BattleSession拆分开发规则.md} 4.1 的 service 层；scope 为 in-battle，
 * owner 为 {@code BattleActorRuntime} 单虚拟线程，状态用普通 HashMap，SHALL NOT 加锁 / volatile /
 * 原子类 / 并发容器。单位数据载体 SHALL NOT 保存本类实例或能力域窄接口字段。
 */
public class UnitCapabilityProvider implements InBattleService {

    private final Map<Long, MoveHolder> moveHolders = new HashMap<>();

    /** 写入 FORCE 位移持有者回调，按单位 objGuid 归属本场战斗。 */
    public void setMoveHolder(GameUnit unit, MoveHolder holder) {
        if (unit != null) {
            moveHolders.put(unit.getObjectId(), holder);
        }
    }

    /** 读取 FORCE 位移持有者回调；未设置时返回 null，与迁出前语义一致。 */
    public MoveHolder getMoveHolder(GameUnit unit) {
        return unit == null ? null : moveHolders.get(unit.getObjectId());
    }
}
