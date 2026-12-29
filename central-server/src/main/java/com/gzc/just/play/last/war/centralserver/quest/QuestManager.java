package com.gzc.just.play.last.war.centralserver.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.inject.Inject;

import lombok.extern.slf4j.Slf4j;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.global.DirectExecutor;
import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.centralserver.quest.model.QuestProgress;
import com.gzc.just.play.last.war.centralserver.quest.model.Status;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

@Slf4j
public class QuestManager implements ProcessService {

    private final QuestRepository questRepository;

    private final QuestProgressRepository questProgressRepository;

    private final StatusRepository statusRepository;

    private final StatusCache statusCache;

    private final Map<Long, Quest> questCache = new HashMap<>();

    private final Map<Long, List<QuestProgress>> playerQuestCache = new HashMap<>();

    /**
     * 异步执行器：默认同步串行（C++ 主线程语义）。
     * 由图入口注入 CentralActorExecutor 后走全局 actor 命令队列。
     */
    private Executor actorExecutor = new DirectExecutor();

    /**
     * 构造任务业务状态中心，三个仓储接口与状态缓存由编译期子图注入。
     *
     * @param questRepository 任务仓储接口
     * @param questProgressRepository 任务进度仓储接口
     * @param statusRepository 状态仓储接口
     * @param statusCache 状态缓存接口
     */
    @Inject
    public QuestManager(QuestRepository questRepository, QuestProgressRepository questProgressRepository,
        StatusRepository statusRepository, StatusCache statusCache) {
        this.questRepository = questRepository;
        this.questProgressRepository = questProgressRepository;
        this.statusRepository = statusRepository;
        this.statusCache = statusCache;
    }

    public void initializePlayerQuests(Long playerId) {
        if (!isValidPlayerId(playerId)) {
            return;
        }

        try {
            List<QuestProgress> existingProgress = questProgressRepository.findByPlayerId(playerId);
            if (!existingProgress.isEmpty()) {
                playerQuestCache.put(playerId, new ArrayList<>(existingProgress));
                log.debug("Player {} already has quest progress", playerId);
                return;
            }

            int userLevel = Math.max(1, resolvePlayerLevel(playerId));
            List<Quest> initialQuests = questRepository.findByLevelRequiredLessThanEqualOrderByLevelRequired(userLevel);
            int initializedCount = 0;
            for (Quest quest : initialQuests) {
                if (quest == null || hasPrerequisites(quest)) {
                    continue;
                }
                questProgressRepository.save(buildAcceptedProgress(playerId, quest.getId()));
                initializedCount++;
            }

            playerQuestCache.remove(playerId);
            log.info("Initialized {} quests for player {} at level {}", initializedCount, playerId, userLevel);
        } catch (Exception e) {
            log.error("Error initializing quests for player {}", playerId, e);
        }
    }

    public List<Quest> getPlayerQuests(Long playerId) {
        if (!isValidPlayerId(playerId)) {
            return Collections.emptyList();
        }

        try {
            List<Quest> quests = new ArrayList<>();
            for (QuestProgress progress : getQuestProgress(playerId)) {
                Quest quest = getQuest(progress.getQuestId());
                if (quest != null) {
                    quests.add(copyQuestWithProgress(quest, progress));
                }
            }
            return quests;
        } catch (Exception e) {
            log.error("Error getting quests for player {}", playerId, e);
            return Collections.emptyList();
        }
    }

    public CompletableFuture<Boolean> acceptQuest(Long playerId, Long questId) {
        return CompletableFuture.supplyAsync(
            new AcceptQuestSupplier(this, playerId, questId), actorExecutor);
    }

    public boolean completeQuest(Long playerId, Long questId) {
        if (!isValidPlayerId(playerId) || questId == null || questId <= 0) {
            return false;
        }

        try {
            Optional<QuestProgress> progressOptional =
                questProgressRepository.findByPlayerIdAndQuestId(playerId, questId);
            if (progressOptional.isEmpty()) {
                log.warn("Quest progress not found: {} for player {}", questId, playerId);
                return false;
            }

            Quest quest = getQuest(questId);
            if (quest == null) {
                log.warn("Quest not found: {}", questId);
                return false;
            }

            return completeQuestInternal(playerId, quest, progressOptional.get());
        } catch (Exception e) {
            log.error("Error completing quest {} for player {}", questId, playerId, e);
            return false;
        }
    }

    public CompletableFuture<Boolean> abandonQuest(Long playerId, Long questId) {
        return CompletableFuture.supplyAsync(
            new AbandonQuestSupplier(this, playerId, questId), actorExecutor);
    }

    public void updateQuestProgress(Long playerId, String questType, int progressValue) {
        if (!isValidPlayerId(playerId) || questType == null || questType.isBlank() || progressValue <= 0) {
            return;
        }

        try {
            List<QuestProgress> progressList = getQuestProgress(playerId);
            for (QuestProgress progress : progressList) {
                if (progress == null || progress.getStatus() != Status.ACCEPTED) {
                    continue;
                }

                Quest quest = getQuest(progress.getQuestId());
                if (quest == null || !questType.equals(quest.getType())) {
                    continue;
                }

                int oldProgress = safeInt(progress.getProgress());
                int targetValue = Math.max(1, safeInt(quest.getTargetValue()));
                int newProgress = Math.min(oldProgress + progressValue, targetValue);
                if (newProgress == oldProgress) {
                    continue;
                }

                progress.setProgress(newProgress);
                if (newProgress >= targetValue) {
                    progress.setStatus(Status.FINISHED);
                    progress.setFinishTime(System.currentTimeMillis());
                }
                questProgressRepository.save(progress);

                log.debug("Updated quest progress: quest={}, player={}, progress={}/{}",
                    progress.getQuestId(), playerId, newProgress, targetValue);

                if (progress.getStatus() == Status.FINISHED) {
                    completeQuestInternal(playerId, quest, progress);
                }
            }

            playerQuestCache.remove(playerId);
        } catch (Exception e) {
            log.error("Error updating quest progress for player {}, type {}, value {}", playerId, questType,
                progressValue, e);
        }
    }

    private boolean completeQuestInternal(Long playerId, Quest quest, QuestProgress progress) {
        if (quest == null || progress == null) {
            return false;
        }
        if (progress.getStatus() == Status.COMPLETED) {
            return false;
        }
        if (progress.getStatus() != Status.FINISHED) {
            log.warn("Quest {} not finished yet for player {}", quest.getId(), playerId);
            return false;
        }

        progress.setStatus(Status.COMPLETED);
        progress.setCompleteTime(System.currentTimeMillis());
        questProgressRepository.save(progress);

        giveQuestRewards(playerId, quest);
        activateNextQuests(playerId, quest);
        playerQuestCache.remove(playerId);
        log.info("Player {} completed quest {}", playerId, quest.getId());
        return true;
    }

    private List<QuestProgress> getQuestProgress(Long playerId) {
        List<QuestProgress> cached = playerQuestCache.get(playerId);
        if (cached == null) {
            List<QuestProgress> loaded = new ArrayList<>(questProgressRepository.findByPlayerId(playerId));
            List<QuestProgress> prev = playerQuestCache.putIfAbsent(playerId, loaded);
            cached = prev != null ? prev : loaded;
        }
        return cached;
    }

    private Quest getQuest(Long questId) {
        if (questId == null || questId <= 0) {
            return null;
        }
        Quest cached = questCache.get(questId);
        if (cached == null) {
            Quest loaded = questRepository.findById(questId).orElse(null);
            if (loaded != null) {
                Quest prev = questCache.putIfAbsent(questId, loaded);
                cached = prev != null ? prev : loaded;
            }
        }
        return cached;
    }

    private boolean arePrerequisitesCompleted(Long playerId, Quest quest) {
        if (!hasPrerequisites(quest)) {
            return true;
        }

        for (Long prerequisiteId : parsePrerequisiteIds(quest.getPrerequisites())) {
            Optional<QuestProgress> progressOptional =
                questProgressRepository.findByPlayerIdAndQuestId(playerId, prerequisiteId);
            if (progressOptional.isEmpty() || progressOptional.get().getStatus() != Status.COMPLETED) {
                return false;
            }
        }
        return true;
    }

    private void giveQuestRewards(Long playerId, Quest quest) {
        Optional<User> userOptional = statusRepository.findById(playerId);
        if (userOptional.isEmpty()) {
            log.warn("User {} not found while granting quest reward {}", playerId,
                quest != null ? quest.getId() : null);
            return;
        }

        User user = userOptional.get();
        if (quest != null && safeInt(quest.getGoldReward()) > 0) {
            user.addGold(quest.getGoldReward());
        }
        if (quest != null && safeInt(quest.getDiamondReward()) > 0) {
            user.addGems(quest.getDiamondReward());
        }
        if (quest != null && safeInt(quest.getExpReward()) > 0) {
            user.addExp(quest.getExpReward());
        }

        saveUser(user);
        log.info("Gave quest rewards to player {} for quest {}: gold={}, diamond={}, exp={}",
            playerId,
            quest != null ? quest.getId() : null,
            quest != null ? safeInt(quest.getGoldReward()) : 0,
            quest != null ? safeInt(quest.getDiamondReward()) : 0,
            quest != null ? safeInt(quest.getExpReward()) : 0);
    }

    private void activateNextQuests(Long playerId, Quest completedQuest) {
        if (completedQuest == null) {
            return;
        }

        int userLevel = resolvePlayerLevel(playerId);
        for (Quest quest : questRepository.findAll()) {
            if (quest == null || !containsPrerequisite(quest, completedQuest.getId())) {
                continue;
            }
            if (questProgressRepository.findByPlayerIdAndQuestId(playerId, quest.getId()).isPresent()) {
                continue;
            }
            if (!arePrerequisitesCompleted(playerId, quest)) {
                continue;
            }
            if (userLevel < safeInt(quest.getLevelRequired())) {
                continue;
            }

            questProgressRepository.save(buildAcceptedProgress(playerId, quest.getId()));
            log.info("Auto-activated quest {} for player {}", quest.getId(), playerId);
        }
    }

    private QuestProgress buildAcceptedProgress(Long playerId, Long questId) {
        QuestProgress progress = new QuestProgress();
        progress.setPlayerId(playerId);
        progress.setQuestId(questId);
        progress.setStatus(Status.ACCEPTED);
        progress.setProgress(0);
        progress.setAcceptTime(System.currentTimeMillis());
        return progress;
    }

    private Quest copyQuestWithProgress(Quest source, QuestProgress progress) {
        Quest copy = new Quest();
        copy.setId(source.getId());
        copy.setName(source.getName());
        copy.setDescription(source.getDescription());
        copy.setType(source.getType());
        copy.setLevelRequired(source.getLevelRequired());
        copy.setTargetValue(source.getTargetValue());
        copy.setGoldReward(source.getGoldReward());
        copy.setDiamondReward(source.getDiamondReward());
        copy.setExpReward(source.getExpReward());
        copy.setPrerequisites(source.getPrerequisites());
        copy.setProgress(progress);
        return copy;
    }

    private int resolvePlayerLevel(Long playerId) {
        Optional<User> found = statusRepository.findById(playerId);
        if (found.isPresent() && found.get().getLevel() != null) {
            return found.get().getLevel();
        }
        return 1;
    }

    private boolean containsPrerequisite(Quest quest, Long prerequisiteId) {
        if (quest == null || prerequisiteId == null || prerequisiteId <= 0 || !hasPrerequisites(quest)) {
            return false;
        }
        return parsePrerequisiteIds(quest.getPrerequisites()).contains(prerequisiteId);
    }

    private boolean hasPrerequisites(Quest quest) {
        return quest != null && quest.getPrerequisites() != null && !quest.getPrerequisites().isBlank();
    }

    private List<Long> parsePrerequisiteIds(String prerequisites) {
        if (prerequisites == null || prerequisites.isBlank()) {
            return Collections.emptyList();
        }

        List<Long> ids = new ArrayList<>();
        for (String part : prerequisites.split(",")) {
            if (part == null || part.isBlank()) {
                continue;
            }
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException e) {
                log.warn("Invalid prerequisite ID: {}", part);
            }
        }
        return ids;
    }

    private void saveUser(User user) {
        statusRepository.save(user);
        statusCache.put(user);
    }

    private boolean isValidPlayerId(Long playerId) {
        return playerId != null && playerId > 0;
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

    /**
     * 注入全局 actor 桥接执行器（由 CentralProcessGraphEntry 建图后显式调用）。
     *
     * @param actorExecutor 全局 actor 命令队列桥接执行器
     */
    public void setActorExecutor(Executor actorExecutor) {
        this.actorExecutor = actorExecutor;
    }
    Boolean computeAcceptQuest(Long playerId, Long questId) {

            if (!isValidPlayerId(playerId) || questId == null || questId <= 0) {
                return false;
            }

            try {
                Quest quest = getQuest(questId);
                if (quest == null) {
                    log.warn("Quest not found: {}", questId);
                    return false;
                }

                if (questProgressRepository.findByPlayerIdAndQuestId(playerId, questId).isPresent()) {
                    log.warn("Player {} already has quest {}", playerId, questId);
                    return false;
                }

                Optional<User> userOptional = statusRepository.findById(playerId);
                if (userOptional.isEmpty()) {
                    log.warn("User not found: {}", playerId);
                    return false;
                }

                User user = userOptional.get();
                if (safeInt(user.getLevel()) < safeInt(quest.getLevelRequired())) {
                    log.warn("User level {} is not enough for quest {}", user.getLevel(), questId);
                    return false;
                }

                if (!arePrerequisitesCompleted(playerId, quest)) {
                    log.warn("Prerequisites not completed for quest {}", questId);
                    return false;
                }

                questProgressRepository.save(buildAcceptedProgress(playerId, questId));
                playerQuestCache.remove(playerId);
                log.info("Player {} accepted quest {}", playerId, questId);
                return true;
            } catch (Exception e) {
                log.error("Error accepting quest {} for player {}", questId, playerId, e);
                return false;
            }
    }

    Boolean computeAbandonQuest(Long playerId, Long questId) {

            if (!isValidPlayerId(playerId) || questId == null || questId <= 0) {
                return false;
            }

            try {
                Optional<QuestProgress> progressOptional =
                    questProgressRepository.findByPlayerIdAndQuestId(playerId, questId);
                if (progressOptional.isEmpty()) {
                    log.warn("Quest progress not found: {} for player {}", questId, playerId);
                    return false;
                }

                QuestProgress progress = progressOptional.get();
                if (progress.getStatus() == Status.COMPLETED) {
                    log.warn("Cannot abandon completed quest {} for player {}", questId, playerId);
                    return false;
                }

                questProgressRepository.delete(progress);
                playerQuestCache.remove(playerId);
                log.info("Player {} abandoned quest {}", playerId, questId);
                return true;
            } catch (Exception e) {
                log.error("Error abandoning quest {} for player {}", questId, playerId, e);
                return false;
            }
    }

}
