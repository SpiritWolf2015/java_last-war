package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitNotifyAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * 单位事件通知（由 GameUnitUtils 按职责拆分，规则 4.1 四层架构）。
 */
@BattleScope
public class GameUnitNotifyService implements InBattleService, GameUnitNotifyAccess {
    @Inject
    public GameUnitNotifyService() {
    }

/** 派发受击事件，由 battle/combat 的 service 调用。 */
    public void notifyDamageTaken(GameUnit unit, int damage) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onDamageTaken(unit, damage);
        }
    }
/** 派发治疗事件，由 battle/combat 的 service 调用。 */
    public void notifyHealthRestored(GameUnit unit, int amount) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onHealthRestored(unit, amount);
        }
    }
/** 派发魔力变化事件，由 battle/combat 的 service 调用。 */
    public void notifyManaRestored(GameUnit unit, int amount) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onManaRestored(unit, amount);
        }
    }
/** 派发死亡事件，由 battle/combat 的 service 调用。 */
    public void notifyDead(GameUnit unit, GameUnit killer) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onDead(unit, killer);
        }
    }
/** 派发复活事件，由 battle/combat 的 service 调用。 */
    public void notifyRevived(GameUnit unit) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onRevived(unit);
        }
    }
/** 派发移动事件，由 battle/move 的 service 调用。 */
    public void notifyMoved(GameUnit unit) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onMoved(unit);
        }
    }
/** 派发击杀成就事件，由 battle/combat 的 service 调用。 */
    public void notifyKillAchieved(GameUnit unit, GameUnit victim) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onKillAchieved(unit, victim);
        }
    }
}
