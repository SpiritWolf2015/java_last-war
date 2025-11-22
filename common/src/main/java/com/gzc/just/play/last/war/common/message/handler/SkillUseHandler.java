package com.gzc.just.play.last.war.common.message.handler;

import com.gzc.just.play.last.war.common.battle.BattleManager;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Skill use message handler
 */
@Component
public class SkillUseHandler implements MessageHandlerInterface {

    private static final Logger log = LoggerFactory.getLogger(SkillUseHandler.class);
    
    private final BattleManager battleManager;
    private final ObjectMapper objectMapper;
    
    public SkillUseHandler(BattleManager battleManager, ObjectMapper objectMapper) {
        this.battleManager = battleManager;
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(Long playerId, Object messageData) {
        try {
            // Parse skill data
            Map<String, Object> skillData = objectMapper.convertValue(messageData, Map.class);
            
            Long skillId = Long.valueOf(skillData.get("skillId").toString());
            Long targetId = skillData.containsKey("targetId") ? 
                Long.valueOf(skillData.get("targetId").toString()) : null;
            
            // Process skill use logic
            if (battleManager.isPlayerInBattle(playerId)) {
                battleManager.processSkillUse(playerId, skillId, targetId);
            } else {
                log.warn("Player {} is not in a battle but tried to use skill {}", playerId, skillId);
            }
            
            log.debug("Player {} used skill {} on target {}", playerId, skillId, targetId);
        } catch (Exception e) {
            log.error("Error processing skill use for player: {}", playerId, e);
        }
    }
}