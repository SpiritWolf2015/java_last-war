package com.gzc.just.play.last.war.centralserver.repository;

import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.model.Player;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/**
 * 中央服务器的玩家数据访问接口
 */
public interface CentralPlayerRepository extends CrudRepository<Player, Long> {

    /**
     * 根据用户名查询玩家
     */
    Optional<Player> findByUsername(String username);

    /**
     * 根据邮箱查询玩家
     */
    Optional<Player> findByEmail(String email);

    /**
     * 根据用户名判断玩家是否存在
     */
    boolean existsByUsername( String username);

    /**
     * 根据邮箱判断玩家是否存在
     */
    boolean existsByEmail( String email);

    /**
     * 根据用户名和密码查询玩家
     */
    Optional<Player> findByUsernameAndPassword(String username, String password);
}
