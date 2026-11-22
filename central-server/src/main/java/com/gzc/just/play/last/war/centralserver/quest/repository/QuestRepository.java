package com.gzc.just.play.last.war.centralserver.quest.repository;

import java.util.List;

import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface QuestRepository extends CrudRepository<Quest, Long> {

    List<Quest> findByLevelRequiredLessThanEqualOrderByLevelRequired(Integer level);

    List<Quest> findByTypeOrderByLevelRequired(String type);

    List<Quest> findQuestsByLevelRange( Integer minLevel,  Integer maxLevel);

    List<Quest> findQuestsWithPrerequisites();
}
