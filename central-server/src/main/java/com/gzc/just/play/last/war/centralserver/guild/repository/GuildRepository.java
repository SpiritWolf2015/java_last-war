package com.gzc.just.play.last.war.centralserver.guild.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;

@Repository
public interface GuildRepository extends JpaRepository<Guild, Long> {

    Optional<Guild> findByName(String name);
}
