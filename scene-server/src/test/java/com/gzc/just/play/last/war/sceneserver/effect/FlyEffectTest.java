package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("FlyEffect最小闭环测试")
class FlyEffectTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
            if (targets != null) {
                for (GameUnit t : targets) {
                    if (t != null) {
                        triggeredTargets.add(t.getObjectId());
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("到达命中时刻后触发hitNextEffectIds")
    void triggersHitNextEffectsWhenArrived() {
        RecordingSession session = new RecordingSession(3L, "fly-test");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(30001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(30002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosition()).thenReturn(new Position(10, 0, 0));

        when(caster.isEnemy(target)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(92001);
        cfg.setEffectType(EffectConfig.EffectType.FLY);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setProjectileSpeed(10f); // 10单位/秒，dist=10 -> 1000ms
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, Collections.singletonList(target), 1000);
        session.addEffect(fly, 1000);

        // 未到点：不触发
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), session.triggeredTargets);

        // 到点：触发一次
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(30002L), session.triggeredTargets);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }
}
