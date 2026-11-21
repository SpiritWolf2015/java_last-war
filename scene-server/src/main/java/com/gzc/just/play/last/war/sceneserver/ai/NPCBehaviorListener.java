package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC行为监听器接口
 */
public interface NPCBehaviorListener {
    /**
     * 状态变化事件
     *
     * @param npc NPC单位
     * @param oldState 旧状态
     * @param newState 新状态
     * @param currentTime 当前时间
     */
    void onStateChanged(NPC npc, AIState oldState, AIState newState, long currentTime);
}
