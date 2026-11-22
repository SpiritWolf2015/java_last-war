package com.gzc.just.play.last.war.centralserver.character.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.character.model.Character;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/**
 * 角色数据访问接口
 */
public interface CharacterRepository extends CrudRepository<Character, Long> {

    /**
     * 根据用户ID查找所有角色
     */
    List<Character> findByUserId(Long userId);

    /**
     * 根据用户ID和角色名查找角色
     */
    Optional<Character> findByUserIdAndCharacterName(Long userId, String characterName);

    /**
     * 查找用户的主角色
     */
    Optional<Character> findByUserIdAndIsMainTrue(Long userId);

    /**
     * 根据职业查找角色
     */
    List<Character> findByCharacterClass(Integer characterClass);

    /**
     * 查找战斗力最高的角色
     */
    Optional<Character> findStrongestCharacter( Long userId);

    /**
     * 查找指定等级范围的角色
     */
    List<Character> findByLevelBetween(Integer minLevel, Integer maxLevel);
}
