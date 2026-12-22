package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.protobuf.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

@ExtendWith(MockitoExtension.class)
@DisplayName("GuideKillNotifyService：引导战 301 击杀表现（S29/S30）")
class GuideKillNotifyServiceTest {

    @Mock
    private BattleGuideAccess guideAccess;

    @Mock
    private BattleNotifyGateway notifyGateway;

    private GuideKillNotifyService service;

    @BeforeEach
    void setUp() {
        service = new GuideKillNotifyService(guideAccess, notifyGateway);
    }

    @Test
    @DisplayName("S29 英雄击杀英雄与建筑击毁 SHALL 各下发一条 301")
    void s29_heroKillsHeroAndBuildingDeadShallNotify301() {
        when(guideAccess.supportsGuideBattleSpecialization()).thenReturn(true);
        Hero deadHero = heroUnit(1001L, GameObjectType.HERO);
        Hero killerHero = heroUnit(2002L, GameObjectType.HERO);
        NPC building = npcUnit(3003L, GameObjectType.BUILDING);

        service.onUnitDead(deadHero, killerHero);
        service.onUnitDead(building, killerHero);

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(notifyGateway, times(2))
            .sendMsgToAllWatcher(captor.capture(), eq(GuideKillConsts.MSG_ID_GUIDE_KILLS_INFO));
        GSToGC.GuideKillsInfo first = (GSToGC.GuideKillsInfo) captor.getAllValues().get(0);
        GSToGC.GuideKillsInfo second = (GSToGC.GuideKillsInfo) captor.getAllValues().get(1);
        assertEquals(2002L, first.getGuid());
        assertEquals(GameObjectType.HERO.getCode(), first.getNpctype());
        assertEquals(2002L, second.getGuid());
        assertEquals(GameObjectType.BUILDING.getCode(), second.getNpctype());
    }

    @Test
    @DisplayName("S30 非引导战与不满足条件的死亡 SHALL NOT 下发 301")
    void s30_normalBattleAndUnmatchedDeathsShallNotNotify301() {
        when(guideAccess.supportsGuideBattleSpecialization()).thenReturn(false);
        Hero deadHero = heroUnit(1001L, GameObjectType.HERO);
        Hero killerHero = heroUnit(2002L, GameObjectType.HERO);
        service.onUnitDead(deadHero, killerHero);

        lenient().when(guideAccess.supportsGuideBattleSpecialization()).thenReturn(true);
        NPC monster = npcUnit(4004L, GameObjectType.MONSTER);
        service.onUnitDead(monster, killerHero);
        NPC npcKiller = npcUnit(5005L, GameObjectType.SOLDIER);
        service.onUnitDead(deadHero, npcKiller);
        service.onUnitDead(null, killerHero);
        service.onUnitDead(deadHero, null);

        verify(notifyGateway, never()).sendMsgToAllWatcher(any(Message.class),
            eq(GuideKillConsts.MSG_ID_GUIDE_KILLS_INFO));
    }

    private Hero heroUnit(long objectId, GameObjectType type) {
        Hero hero = mock(Hero.class);
        lenient().when(hero.getObjectId()).thenReturn(objectId);
        lenient().when(hero.getObjectType()).thenReturn(type);
        return hero;
    }

    private NPC npcUnit(long objectId, GameObjectType type) {
        NPC npc = mock(NPC.class);
        lenient().when(npc.getObjectId()).thenReturn(objectId);
        lenient().when(npc.getObjectType()).thenReturn(type);
        return npc;
    }
}
