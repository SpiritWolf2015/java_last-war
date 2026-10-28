package com.gzc.just.play.last.war.common.quest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务管理器
 */
@Component
public class QuestManager {
    
    private static final Logger log = LoggerFactory.getLogger(QuestManager.class);
    
    // 玩家任务缓存
    private final ConcurrentHashMap<Long, List<Quest>> playerQuests = new ConcurrentHashMap<>();
    
    // 任务模板
    private final ConcurrentHashMap<Integer, QuestTemplate> questTemplates = new ConcurrentHashMap<>();
    
    /**
     * 获取玩家任务列表
     * @param playerId 玩家ID
     * @return 任务列表
     */
    public List<Quest> getPlayerQuests(Long playerId) {
        return playerQuests.computeIfAbsent(playerId, this::initializePlayerQuests);
    }
    
    /**
     * 给玩家添加任务
     * @param playerId 玩家ID
     * @param quest 任务对象
     * @return 是否添加成功
     */
    public boolean addQuest(Long playerId, Quest quest) {
        List<Quest> quests = getPlayerQuests(playerId);
        quests.add(quest);
        
        log.info("Added quest {} to player {}", quest.getId(), playerId);
        return true;
    }
    
    /**
     * 完成任务
     * @param playerId 玩家ID
     * @param questId 任务ID
     * @return 是否完成成功
     */
    public boolean completeQuest(Long playerId, Long questId) {
        List<Quest> quests = getPlayerQuests(playerId);
        
        for (int i = 0; i < quests.size(); i++) {
            Quest quest = quests.get(i);
            if (quest != null && quest.getId().equals(questId)) {
                quest.setStatus(QuestStatus.COMPLETED);
                log.info("Player {} completed quest {}", playerId, questId);
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * 放弃任务
     * @param playerId 玩家ID
     * @param questId 任务ID
     * @return 是否放弃成功
     */
    public boolean abandonQuest(Long playerId, Long questId) {
        List<Quest> quests = getPlayerQuests(playerId);
        
        for (int i = 0; i < quests.size(); i++) {
            Quest quest = quests.get(i);
            if (quest != null && quest.getId().equals(questId)) {
                quest.setStatus(QuestStatus.ABANDONED);
                log.info("Player {} abandoned quest {}", playerId, questId);
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * 初始化玩家任务
     * @param playerId 玩家ID
     * @return 初始任务列表
     */
    private List<Quest> initializePlayerQuests(Long playerId) {
        // 简单实现：真实游戏里这里应该从数据库加载
        return List.of();
    }
    
    /**
     * 任务实体类
     */
    public static class Quest {
        private final Long id;
        private String title;
        private String description;
        private QuestStatus status;
        
        public Quest(Long id, String title, String description) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.status = QuestStatus.ACTIVE;
        }
        
        public Long getId() {
            return id;
        }
        
        public String getTitle() {
            return title;
        }
        
        public String getDescription() {
            return description;
        }
        
        public QuestStatus getStatus() {
            return status;
        }
        
        public void setStatus(QuestStatus status) {
            this.status = status;
        }
    }
    
    /**
     * 任务模板类
     */
    public static class QuestTemplate {
        private final Integer id;
        private final String name;
        private final String description;
        private final Map<String, Object> rewards;
        
        public QuestTemplate(Integer id, String name, String description, Map<String, Object> rewards) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.rewards = rewards;
        }
        
        public Integer getId() {
            return id;
        }
        
        public String getName() {
            return name;
        }
        
        public String getDescription() {
            return description;
        }
        
        public Map<String, Object> getRewards() {
            return rewards;
        }
    }
    
    /**
     * 任务状态枚举
     */
    public enum QuestStatus {
        ACTIVE,
        COMPLETED,
        ABANDONED
    }
}