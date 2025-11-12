package com.gzc.just.play.last.war.config;

/**
 * 物品配置类
 */
public class GoodsConfig {
    private int id;
    private String name;
    private int price;             // 价格
    private int sellPrice;          // 出售价格
    private int maxStack;           // 最大堆叠数量
    
    public GoodsConfig() {
    }
    
    public GoodsConfig(int id, String name, int price, int sellPrice, int maxStack) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.sellPrice = sellPrice;
        this.maxStack = maxStack;
    }
    
    // Getters and Setters
    public int getId() {
        return id;
    }
    
    public void setId(int id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public int getPrice() {
        return price;
    }
    
    public void setPrice(int price) {
        this.price = price;
    }
    
    public int getSellPrice() {
        return sellPrice;
    }
    
    public void setSellPrice(int sellPrice) {
        this.sellPrice = sellPrice;
    }
    
    public int getMaxStack() {
        return maxStack;
    }
    
    public void setMaxStack(int maxStack) {
        this.maxStack = maxStack;
    }
}