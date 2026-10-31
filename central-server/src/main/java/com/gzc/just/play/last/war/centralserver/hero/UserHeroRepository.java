package com.gzc.just.play.last.war.centralserver.hero;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 玩家英雄数据访问（对齐 C++ CCSUserMgr::GetUserHeros） */
public interface UserHeroRepository extends JpaRepository<UserHero, Long> {

    List<UserHero> findByUserId(Long userId);
}
