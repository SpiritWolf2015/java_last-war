package com.gzc.just.play.last.war.sceneserver.battle.config;

import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.processor.VirtualThreadBattleMessageProcessor;

@Component
public class BattleProcessorInitializer {

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;
    private final VirtualThreadBattleMessageProcessor virtualThreadBattleMessageProcessor;

    public BattleProcessorInitializer(EnhancedBattleSessionManager enhancedBattleSessionManager,
                                      VirtualThreadBattleMessageProcessor virtualThreadBattleMessageProcessor) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.virtualThreadBattleMessageProcessor = virtualThreadBattleMessageProcessor;
    }

    @PostConstruct
    public void init() {
        enhancedBattleSessionManager.setBattleMessageProcessor(virtualThreadBattleMessageProcessor);
    }
}
