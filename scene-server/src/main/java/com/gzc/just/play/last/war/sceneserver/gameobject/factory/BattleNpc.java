package com.gzc.just.play.last.war.sceneserver.gameobject.factory;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/** BattleNpc：可实例化的 NPC 具名子类（替代空匿名子类）。 */
public class BattleNpc extends NPC {

    public BattleNpc(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed,
        BattleCapabilityBundle battleContext) {
        super(objectId, npcTypeId, npcName, camp, maxHealth, maxMana, attack, defense, speed,
            battleContext);
    }
}
