package com.gzc.just.play.last.war.centralserver.guild.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.guild.model.GuildMember;
import com.gzc.just.play.last.war.centralserver.guild.model.Role;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface GuildMemberRepository extends CrudRepository<GuildMember, Long> {

    Optional<GuildMember> findByPlayerId(Long playerId);

    List<GuildMember> findByGuildId(Long guildId);

    List<GuildMember> findByGuildIdAndRole(Long guildId, Role role);

    int countByGuildId( Long guildId);

    List<GuildMember> findByGuildIdOrderByRole( Long guildId);

}
