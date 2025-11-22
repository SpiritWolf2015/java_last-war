package com.gzc.just.play.last.war.centralserver.guild.repository;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GuildRepository extends JpaRepository<Guild, Long> {
    
    Optional<Guild> findByName(String name);
}
