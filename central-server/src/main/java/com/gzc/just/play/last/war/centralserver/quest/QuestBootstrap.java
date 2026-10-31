package com.gzc.just.play.last.war.centralserver.quest;

import java.util.List;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.battle.BattleQuestTypes;
import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;

/**
 * 默认任务模板引导器。
 * 只在任务表为空或缺少最小战斗任务类型时补齐基础模板，避免 Central 侧任务分发链空转。
 */
@Component
public class QuestBootstrap {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuestBootstrap.class);

    private final QuestRepository questRepository;

    public QuestBootstrap(QuestRepository questRepository) {
        this.questRepository = questRepository;
    }

    @PostConstruct
    public void ensureDefaultBattleQuests() {
        try {
            createIfMissing(new Quest(
                    "参与首战",
                    "完成 1 场战斗",
                    BattleQuestTypes.GAME_PLAY,
                    1,
                    1,
                    100,
                    0,
                    50));
            createIfMissing(new Quest(
                    "拿下首胜",
                    "赢得 1 场战斗",
                    BattleQuestTypes.GAME_WIN,
                    1,
                    1,
                    150,
                    0,
                    80));
            createIfMissing(new Quest(
                    "锋线击杀",
                    "累计击杀 10 名英雄",
                    BattleQuestTypes.KILL_PLAYER,
                    1,
                    10,
                    200,
                    10,
                    120));
            createIfMissing(new Quest(
                    "拆塔先锋",
                    "累计摧毁 3 座建筑",
                    BattleQuestTypes.KILL_BUILD,
                    1,
                    3,
                    180,
                    5,
                    100));
        } catch (Exception e) {
            LOGGER.warn("Failed to bootstrap default battle quests", e);
        }
    }

    private void createIfMissing(Quest quest) {
        List<Quest> existing = questRepository.findByTypeOrderByLevelRequired(quest.getType());
        if (existing != null && !existing.isEmpty()) {
            return;
        }
        questRepository.save(quest);
        LOGGER.info("Bootstrapped default quest: type={}, name={}", quest.getType(), quest.getName());
    }
}
