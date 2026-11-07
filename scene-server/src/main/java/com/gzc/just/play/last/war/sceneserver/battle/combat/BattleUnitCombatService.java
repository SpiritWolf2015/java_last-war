package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗单位逻辑服务：承接从 GameUnit 贫血化迁出的状态变更逻辑。
 *
 * <p>当前只承载复活状态计时（批次 3c）；伤害计算链与死亡复活多态链按
 * battle-pojo-anemia 的 3a / 3b 子批逐步迁入。无状态，由本场 BattleSession 持有，
 * 调用方经 BattleLifecycleAccess 窄接口访问，不提供跨战斗的全局反查入口。
 */
public class BattleUnitCombatService implements InBattleService {

    /**
     * 进入回生动作 / 中间态，对齐迁移前 GameUnit.beginReliving。
     *
     * @param unit 目标单位
     * @param reliveEndTimeMillis 回生到期时间（毫秒），负值按 0 处理
     */
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        unit.setReliving(true);
        unit.setReliveEndTimeMillis(Math.max(0, reliveEndTimeMillis));
    }

    /**
     * 结束回生动作 / 中间态，对齐迁移前 GameUnit.endReliving。
     *
     * @param unit 目标单位
     */
    public void endReliving(GameUnit unit) {
        unit.setReliving(false);
        unit.setReliveEndTimeMillis(0);
    }
}
