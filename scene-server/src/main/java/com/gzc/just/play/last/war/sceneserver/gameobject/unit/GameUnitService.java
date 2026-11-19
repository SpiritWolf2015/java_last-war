package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 游戏单位就近业务服务：承接 {@link GameUnit} 贫血化过程迁出的事件派发与数值归一化逻辑。
 *
 * <p>D2a 首个子批把 {@code D1_ALLOWED_METHODS} 登记的 8 项（7 个 notify 与
 * {@code normalizePermille}）从 pojo 迁到本服务；其余方法按后续子批推进。
 * 服务无状态、不持有战斗运行态，方法经参数显式接收单位实例，逻辑与迁出前逐字一致。
 */
public final class GameUnitService implements InBattleService {

    private GameUnitService() {
    }

    /** 派发受击事件，由 battle/combat 的 service 调用。 */
    public static void notifyDamageTaken(GameUnit unit, int damage) {
        unit.getListeners().forEach(listener -> listener.onDamageTaken(unit, damage));
    }

    /** 派发治疗事件，由 battle/combat 的 service 调用。 */
    public static void notifyHealthRestored(GameUnit unit, int amount) {
        unit.getListeners().forEach(listener -> listener.onHealthRestored(unit, amount));
    }

    /** 派发魔力变化事件，由 battle/combat 的 service 调用。 */
    public static void notifyManaRestored(GameUnit unit, int amount) {
        unit.getListeners().forEach(listener -> listener.onManaRestored(unit, amount));
    }

    /** 派发死亡事件，由 battle/combat 的 service 调用。 */
    public static void notifyDead(GameUnit unit, GameUnit killer) {
        unit.getListeners().forEach(listener -> listener.onDead(unit, killer));
    }

    /** 派发复活事件，由 battle/combat 的 service 调用。 */
    public static void notifyRevived(GameUnit unit) {
        unit.getListeners().forEach(listener -> listener.onRevived(unit));
    }

    /** 派发移动事件，由 battle/move 的 service 调用。 */
    public static void notifyMoved(GameUnit unit) {
        unit.getListeners().forEach(listener -> listener.onMoved(unit));
    }

    /** 派发击杀成就事件，由 battle/combat 的 service 调用。 */
    public static void notifyKillAchieved(GameUnit unit, GameUnit victim) {
        unit.getListeners().forEach(listener -> listener.onKillAchieved(unit, victim));
    }

    /**
     * 归一化千分比数值：兼容 [0,1] 比例入参并截断到 [0,1000]。
     *
     * @param value 原始数值
     * @return 归一化后的千分比
     */
    public static float normalizePermille(float value) {
        float v = value;
        if (v <= 1.0f && v >= 0.0f) {
            v = v * 1000.0f;
        }
        if (v < 0.0f) {
            return 0.0f;
        }
        if (v > 1000.0f) {
            return 1000.0f;
        }
        return v;
    }
}
