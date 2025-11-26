package com.gzc.just.play.last.war.sceneserver.repository;

import com.gzc.just.play.last.war.sceneserver.entity.PlayerAttribute;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 玩家属性数据访问接口
 */
@Repository
public interface PlayerAttributeRepository extends JpaRepository<PlayerAttribute, Long> {
    
    /**
     * 根据玩家ID和属性类型查找
     */
    Optional<PlayerAttribute> findByPlayerIdAndAttributeType(Long playerId, Integer attributeType);
    
    /**
     * 根据玩家ID和属性类型查找（仅有效记录）
     */
    Optional<PlayerAttribute> findByPlayerIdAndAttributeTypeAndIsActiveTrue(Long playerId, Integer attributeType);
    
    /**
     * 查找玩家的所有属性
     */
    List<PlayerAttribute> findByPlayerId(Long playerId);
    
    /**
     * 查找玩家的所有有效属性
     */
    List<PlayerAttribute> findByPlayerIdAndIsActiveTrue(Long playerId);
    
    /**
     * 查找指定类型的属性
     */
    List<PlayerAttribute> findByAttributeTypeAndIsActiveTrue(Integer attributeType);
    
    /**
     * 根据属性名称查找
     */
    List<PlayerAttribute> findByAttributeNameAndIsActiveTrue(String attributeName);
    
    /**
     * 查找玩家的指定属性
     */
    Optional<PlayerAttribute> findByPlayerIdAndAttributeNameAndIsActiveTrue(Long playerId, String attributeName);
    
    /**
     * 自定义查询：获取玩家的属性总览
     */
    @Query("SELECT pa FROM PlayerAttribute pa WHERE pa.playerId = :playerId AND pa.isActive = true ORDER BY pa.attributeType, pa.attributeName")
    List<PlayerAttribute> findPlayerAttributesOverview(@Param("playerId") Long playerId);
    
    /**
     * 分页查询玩家属性
     */
    Page<PlayerAttribute> findByPlayerIdAndIsActiveTrue(Long playerId, Pageable pageable);
}