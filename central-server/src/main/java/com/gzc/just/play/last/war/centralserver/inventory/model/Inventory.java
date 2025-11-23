package com.gzc.just.play.last.war.centralserver.inventory.model;

import lombok.Data;
import jakarta.persistence.*;
import java.util.List;

/**
 * Inventory entity class
 */
@Data
@Entity
@Table(name = "inventory")
public class Inventory {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "player_id", nullable = false)
    private Long playerId;
    
    @Column(name = "max_slots", nullable = false)
    private Integer maxSlots = 50;
    
    @Column(name = "used_slots", nullable = false)
    private Integer usedSlots = 0;
    
    @Column(name = "create_time", nullable = false)
    private Long createTime;
    
    @Transient
    private List<ItemStack> items;
    
    public Integer getUsedSlots() {
        return usedSlots;
    }
    
    public void setUsedSlots(Integer usedSlots) {
        this.usedSlots = usedSlots;
    }
    
    public Integer getMaxSlots() {
        return maxSlots;
    }
    
    public void setMaxSlots(Integer maxSlots) {
        this.maxSlots = maxSlots;
    }
}
