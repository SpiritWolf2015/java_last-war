package com.gzc.just.play.last.war.sceneserver.battle.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("效果链展开(AddEffectsFromCfg)测试")
class EffectChainExpansionTest {

    @Test
    @DisplayName("Begin触发startNextEffectIds: 创建第一段效果时自动展开下一段")
    void startNextEffectsAreExpandedOnBegin() {
        // 准备 battle/session + caster（用于 unit->session 反查）
        BattleSession session = BattleSessions.create(1L, "chain-test");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(10001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);

        // 注册两段效果配置：90001(begin -> 90002)
        SkillConfigManager mgr = session.getCapabilityBundle().getSkillConfig();

        EffectConfig e1 = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        e1.setEffectId(90001);
        e1.setEffectType(EffectType.BUFF);
        e1.setEffectName("ChainStart");
        e1.addStartNextEffectId(90002);
        mgr.registerEffectConfig(e1);

        EffectConfig e2 = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        e2.setEffectId(90002);
        e2.setEffectType(EffectType.BUFF);
        e2.setEffectName("ChainNext");
        mgr.registerEffectConfig(e2);

        long now = 1000;
        session.addEffectsFromCfg(List.of(90001), caster, Collections.emptyList(), now);

        // effect1 begin 时应自动把 effect2 加入调度器
        assertEquals(2, session.getEffectManager().getActiveEffectCount());

        // 清理 unit->session 绑定，避免污染其他测试
        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
    }
}
