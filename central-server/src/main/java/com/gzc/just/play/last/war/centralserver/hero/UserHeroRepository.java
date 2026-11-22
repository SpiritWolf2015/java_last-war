package com.gzc.just.play.last.war.centralserver.hero;

import java.util.List;

import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/** 玩家英雄数据访问（对齐 C++ CCSUserMgr::GetUserHeros） */
public interface UserHeroRepository extends CrudRepository<UserHero, Long> {

    List<UserHero> findByUserId(Long userId);
}
