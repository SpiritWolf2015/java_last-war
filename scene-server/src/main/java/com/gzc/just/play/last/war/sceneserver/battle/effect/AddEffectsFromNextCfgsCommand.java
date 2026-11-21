package com.gzc.just.play.last.war.sceneserver.battle.effect;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 效果链按下一效果配置追加的 battle 线程命令，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class AddEffectsFromNextCfgsCommand implements BattleCommand {

    private final BattleEffectChainFacade facade;

    private final List<EffectConfig.NextEffectCfg> nextCfgs;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long nowMillis;

    private final GameUnit startSkillUnit;

    private final Skill sourceSkill;

    private final Position chainPos;

    private final Vector3 chainDir;

    private final int depth;

    /** 构造效果链追加命令。 */
    public AddEffectsFromNextCfgsCommand(BattleEffectChainFacade facade,
        List<EffectConfig.NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos,
        Vector3 chainDir, int depth) {
        this.facade = facade;
        this.nextCfgs = nextCfgs;
        this.caster = caster;
        this.targets = targets;
        this.nowMillis = nowMillis;
        this.startSkillUnit = startSkillUnit;
        this.sourceSkill = sourceSkill;
        this.chainPos = chainPos;
        this.chainDir = chainDir;
        this.depth = depth;
    }

    @Override
    public void execute(BattleSession session) {
        facade.addEffectsFromNextCfgsInternal(nextCfgs, caster, targets, nowMillis, startSkillUnit,
            sourceSkill, chainPos, chainDir, depth);
    }
}
