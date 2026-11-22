package com.gzc.just.play.last.war.centralserver.guild.repository;

import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface GuildRepository extends CrudRepository<Guild, Long> {

    Optional<Guild> findByName(String name);
}
