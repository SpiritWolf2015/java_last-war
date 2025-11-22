package com.gzc.just.play.last.war.centralserver.guild.model;



import jakarta.persistence.*;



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

    

    @Enumerated(EnumType.STRING)

    @Column(nullable = false)

    private Role role = Role.MEMBER;

    

    @Column(name = "join_time")

    private Long joinTime;

    

    public enum Role {

        LEADER,

        OFFICER,

        MEMBER;

        

        public int getPriority() {

            return ordinal();

        }

    }

    

    public GuildMember() {}

    

    public GuildMember(Long guildId, Long playerId, Role role) {

        this.guildId = guildId;

        this.playerId = playerId;

        this.role = role;

        this.joinTime = System.currentTimeMillis();

    }

    

    // Getters and Setters

    public Long getId() {

        return id;

    }

    

    public void setId(Long id) {

        this.id = id;

    }

    

    public Long getGuildId() {

        return guildId;

    }

    

    public void setGuildId(Long guildId) {

        this.guildId = guildId;

    }

    

    public Long getPlayerId() {

        return playerId;

    }

    

    public void setPlayerId(Long playerId) {

        this.playerId = playerId;

    }

    

    public Role getRole() {

        return role;

    }

    

    public void setRole(Role role) {

        this.role = role;

    }

    

    public Long getJoinTime() {

        return joinTime;

    }

    

    public void setJoinTime(Long joinTime) {

        this.joinTime = joinTime;

    }

}

