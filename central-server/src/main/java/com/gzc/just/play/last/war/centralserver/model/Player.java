package com.gzc.just.play.last.war.centralserver.model;



import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;



@Entity(name = "CentralPlayer")
@Table(name = "players")
public class Player {



    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "player_id")
    private Long id;





    @Column(nullable = false, unique = true)

    private String username;



    @Column(nullable = false)

    private String password;



    @Column(unique = true)

    private String email;



    @Column(name = "nick_name")

    private String nickName;



    @Column(nullable = false)

    private Integer level = 1;



    @Column(nullable = false)

    private Integer experience = 0;



    @Column(nullable = false)

    private Integer gold = 0;



    @Column(nullable = false)

    private Integer diamond = 0;



    @Column(name = "vip_level")

    private Integer vipLevel = 0;



    @Column(name = "create_time")

    private Long createTime;



    @Column(name = "last_login_time")

    private Long lastLoginTime;



    @Column(name = "avatar_url")

    private String avatarUrl;



    public Player() {}



    public Player(String username, String password, String email) {

        this.username = username;

        this.password = password;

        this.email = email;

        this.nickName = username;

        this.createTime = System.currentTimeMillis();

    }



    // Getter 与 Setter

    public Long getId() {

        return id;

    }



    public void setId(Long id) {

        this.id = id;

    }



    public String getUsername() {

        return username;

    }



    public void setUsername(String username) {

        this.username = username;

    }



    public String getPassword() {

        return password;

    }



    public void setPassword(String password) {

        this.password = password;

    }



    public String getEmail() {

        return email;

    }



    public void setEmail(String email) {

        this.email = email;

    }



    public String getNickName() {

        return nickName;

    }



    public void setNickName(String nickName) {

        this.nickName = nickName;

    }



    public Integer getLevel() {

        return level;

    }



    public void setLevel(Integer level) {

        this.level = level;

    }



    public Integer getExperience() {

        return experience;

    }



    public void setExperience(Integer experience) {

        this.experience = experience;

    }



    public Integer getGold() {

        return gold;

    }



    public void setGold(Integer gold) {

        this.gold = gold;

    }



    public Integer getDiamond() {

        return diamond;

    }



    public void setDiamond(Integer diamond) {

        this.diamond = diamond;

    }



    public Integer getVipLevel() {

        return vipLevel;

    }



    public void setVipLevel(Integer vipLevel) {

        this.vipLevel = vipLevel;

    }



    public Long getCreateTime() {

        return createTime;

    }



    public void setCreateTime(Long createTime) {

        this.createTime = createTime;

    }



    public Long getLastLoginTime() {

        return lastLoginTime;

    }



    public void setLastLoginTime(Long lastLoginTime) {

        this.lastLoginTime = lastLoginTime;

    }



    public String getAvatarUrl() {

        return avatarUrl;

    }



    public void setAvatarUrl(String avatarUrl) {

        this.avatarUrl = avatarUrl;

    }



    public String getName() {

        return nickName != null ? nickName : username;

    }



    @Override

    public boolean equals(Object o) {

        if (this == o) return true;

        if (o == null || getClass() != o.getClass()) return false;

        Player player = (Player) o;

        return Objects.equals(id, player.id);

    }



    @Override

    public int hashCode() {

        return Objects.hash(id);

    }



    @Override

    public String toString() {

        return "Player{" +

                "id=" + id +

                ", username='" + username + '\'' +

                ", password='" + password + '\'' +

                ", email='" + email + '\'' +

                ", nickName='" + nickName + '\'' +

                ", level=" + level +

                ", experience=" + experience +

                ", gold=" + gold +

                ", diamond=" + diamond +

                ", vipLevel=" + vipLevel +

                ", createTime=" + createTime +

                ", lastLoginTime=" + lastLoginTime +

                '}';

    }

}
