package com.gzc.just.play.last.war.centralserver.user.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/**
 * 用户数据访问接口
 * 替代C++的用户数据库操作
 */
public interface UserRepository extends CrudRepository<User, Long> {

    /**
     * 根据用户名查找用户
     */
    Optional<User> findByUsername(String username);

    /**
     * 根据昵称查找用户
     */
    Optional<User> findByNickname(String nickname);

    /**
     * 根据公会ID查找所有成员
     */
    List<User> findByGuildId(Long guildId);

    /**
     * 查找在线用户数
     */
    long countByStatus(UserStatus status);

    /**
     * 根据排名分数查找排名前N的用户
     */
    List<User> findTopRankedUsers( int limit);

    /**
     * 查找VIP用户
     */
    List<User> findByIsVipTrue();

    /**
     * 查找VIP已过期的用户
     */
    List<User> findExpiredVipUsers( LocalDateTime now);

    /**
     * 查找需要恢复体力的用户
     */
    List<User> findUsersNeedsPowerRecover( LocalDateTime before);

    /**
     * 查找指定时间范围内创建的用户
     */
    List<User> findByCreateTimeBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 查找指定等级范围的用户
     */
    List<User> findByLevelBetween(Integer minLevel, Integer maxLevel);

    /**
     * 查找战斗力最高的用户
     */
    Optional<User> findStrongestUser();

    /**
     * 查找排名前N
     */
    List<User> findTopPlayers( int limit);

}
