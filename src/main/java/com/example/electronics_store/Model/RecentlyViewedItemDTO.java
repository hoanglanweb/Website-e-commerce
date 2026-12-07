package com.example.electronics_store.Model;

import java.math.BigDecimal;

public class RecentlyViewedItemDTO {

    private Long id;
    private String type;
    private String name;
    private String subtitle;
    private String imageUrl;
    private BigDecimal price;
    private String detailUrl;

    public RecentlyViewedItemDTO() {
    }

    public RecentlyViewedItemDTO(Long id,
                                 String type,
                                 String name,
                                 String subtitle,
                                 String imageUrl,
                                 BigDecimal price,
                                 String detailUrl) {
        this.id = id;
        this.type = type;
        this.name = name;
        this.subtitle = subtitle;
        this.imageUrl = imageUrl;
        this.price = price;
        this.detailUrl = detailUrl;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getDetailUrl() {
        return detailUrl;
    }

    public void setDetailUrl(String detailUrl) {
        this.detailUrl = detailUrl;
    }
}