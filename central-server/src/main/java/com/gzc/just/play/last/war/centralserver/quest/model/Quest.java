package com.gzc.just.play.last.war.centralserver.quest.model;



import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;



@Entity

@Table(name = "quests")

public class Quest {



    @Id

    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;



    @Column(nullable = false)

    private String name;



    @Column(nullable = false)

    private String description;



    @Column(nullable = false)

    private String type;



    @Column(name = "level_required", nullable = false)

    private Integer levelRequired = 1;



    @Column(name = "target_value", nullable = false)

    private Integer targetValue = 1;



    @Column(name = "gold_reward")

    private Integer goldReward = 0;



    @Column(name = "diamond_reward")

    private Integer diamondReward = 0;



    @Column(name = "exp_reward")

    private Integer expReward = 0;



    @Column(length = 1000)

    private String prerequisites;



    @Transient

    private QuestProgress progress;



    public Quest() {}



    public Quest(String name, String description, String type, Integer levelRequired,

                 Integer targetValue, Integer goldReward, Integer diamondReward,

                 Integer expReward) {

        this.name = name;

        this.description = description;

        this.type = type;

        this.levelRequired = levelRequired;

        this.targetValue = targetValue;

        this.goldReward = goldReward;

        this.diamondReward = diamondReward;

        this.expReward = expReward;

    }



    // Getter 与 Setter

    public Long getId() {

        return id;

    }



    public void setId(Long id) {

        this.id = id;

    }



    public String getName() {

        return name;

    }



    public void setName(String name) {

        this.name = name;

    }



    public String getDescription() {

        return description;

    }



    public void setDescription(String description) {

        this.description = description;

    }



    public String getType() {

        return type;

    }



    public void setType(String type) {

        this.type = type;

    }



    public Integer getLevelRequired() {

        return levelRequired;

    }



    public void setLevelRequired(Integer levelRequired) {

        this.levelRequired = levelRequired;

    }



    public Integer getTargetValue() {

        return targetValue;

    }



    public void setTargetValue(Integer targetValue) {

        this.targetValue = targetValue;

    }



    public Integer getGoldReward() {

        return goldReward;

    }



    public void setGoldReward(Integer goldReward) {

        this.goldReward = goldReward;

    }



    public Integer getDiamondReward() {

        return diamondReward;

    }



    public void setDiamondReward(Integer diamondReward) {

        this.diamondReward = diamondReward;

    }



    public Integer getExpReward() {

        return expReward;

    }



    public void setExpReward(Integer expReward) {

        this.expReward = expReward;

    }



    public String getPrerequisites() {

        return prerequisites;

    }



    public void setPrerequisites(String prerequisites) {

        this.prerequisites = prerequisites;

    }



    public QuestProgress getProgress() {

        return progress;

    }



    public void setProgress(QuestProgress progress) {

        this.progress = progress;

    }



    @Override

    public boolean equals(Object o) {

        if (this == o) return true;

        if (o == null || getClass() != o.getClass()) return false;

        Quest quest = (Quest) o;

        return Objects.equals(id, quest.id);

    }



    @Override

    public int hashCode() {

        return Objects.hash(id);

    }



    @Override

    public String toString() {

        return "Quest{" +

                "id=" + id +

                ", name='" + name + '\'' +

                ", description='" + description + '\'' +

                ", type='" + type + '\'' +

                ", levelRequired=" + levelRequired +

                ", targetValue=" + targetValue +

                ", goldReward=" + goldReward +

                ", diamondReward=" + diamondReward +

                ", expReward=" + expReward +

                '}';

    }

}
