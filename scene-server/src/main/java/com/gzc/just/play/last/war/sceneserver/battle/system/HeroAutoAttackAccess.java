package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 普攻技能 ID 解析窄接口：由 {@link HeroAutoAttackService} 承接，
 * 供进程级 AI 行为服务持有，避免直接引用战斗内 service 实现类型。
 */
public interface HeroAutoAttackAccess {

    /** 按单位配置解析普攻技能 ID，解析不到返回 0。 */
    int resolveNormalAttackSkillId(BattleConfigLookup config, GameUnit unit);
}
