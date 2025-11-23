package com.gzc.just.play.last.war.centralserver.guild.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "guild_member")
public class GuildMember {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "guild_id", nullable = false)
    private Long guildId;
    
    @Column(name = "player_id", nullable = false)
    private Long playerId;
    
    @Column(name = "player_name", length = 50)
    private String playerName;
    
    @Column(name = "level")
    private Integer level = 1;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.MEMBER;
    
    @Column(name = "contribution")
    private Integer contribution = 0;
    
    @Column(name = "join_time")
    private Long joinTime;
    
    public enum Role {
        LEADER,
        DEPUTY,
        OFFICER,
        MEMBER;
        
        public int getPriority() {
            return ordinal();
        }
    }
    
    public GuildMember(Long guildId, Long playerId, Role role) {
        this.guildId = guildId;
        this.playerId = playerId;
        this.role = role;
        this.joinTime = System.currentTimeMillis();
    }
}
