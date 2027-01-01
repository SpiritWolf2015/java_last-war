package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

@DisplayName("召唤效果(SUMMON)下行协议与创建测试")
class SummonEffectNotifyTest {

    @Test
    @DisplayName("Begin: 创建召唤物并广播 SummonEffect/NotifySummonLifeTime")
    void summonShouldSpawnAndBroadcast() {
        BattleSession session = BattleSessions.create(1L, "summon-test");

        List<GSToGC.SummonEffect> summonEffects = new ArrayList<>();
        List<GSToGC.NotifySummonLifeTime> lifeMsgs = new ArrayList<>();

        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE
                && msg instanceof GSToGC.SummonEffect se) {
                summonEffects.add(se);
                return;
            }
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE
                && msg instanceof GSToGC.NotifySummonLifeTime lm) {
                lifeMsgs.add(lm);
            }
        });

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(30001L);
        when(caster.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(caster.getPosX()).thenReturn((double) (10));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (10));
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));
        when(caster.getPosX()).thenReturn(10.0);
        when(caster.getPosY()).thenReturn(0.0);
        when(caster.getPosZ()).thenReturn(10.0);

        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93001);
        cfg.setEffectType(EffectType.SUMMON);
        cfg.setEffectName("SummonTest");
        cfg.setDuration(5_000);
        cfg.setSummonWayType(2); // Tarpos
        cfg.setSummonNpcTypeIds(List.of(101));
        cfg.setSummonNums(List.of(2));

        long now = 1_000;
        SkillEffect effect = QuerySupport.factory().createEffect(cfg, caster, Collections.emptyList(), now);
        assertNotNull(effect);

        effect.begin();

        assertEquals(3, session.getUnitRegistry().getUnitCount());
        assertEquals(2, summonEffects.size());
        assertEquals(2, lifeMsgs.size());

        for (GSToGC.SummonEffect se : summonEffects) {
            assertEquals(30001L, se.getGuid());
            assertEquals(93001, se.getEffectid());
            assertTrue(se.getNpcguid() > 0);
            assertNotNull(session.getUnitRegistry().getUnit(se.getNpcguid()));
            assertEquals(30001L, session.getUnitRegistry().getUnit(se.getNpcguid()).getMasterGuid());
        }

        for (GSToGC.NotifySummonLifeTime lm : lifeMsgs) {
            assertTrue(lm.getGuid() > 0);
            assertEquals(5_000, lm.getLifetime());
            assertEquals(5_000, lm.getResttime());
        }

        // 清理 unit->session 绑定，避免污染其他测试
        for (GSToGC.SummonEffect se : summonEffects) {
            session.getCapabilityBundle().unregisterUnit(se.getNpcguid(), "test-end");
        }
        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
    }
}
