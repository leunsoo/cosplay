package kr.llowa.server.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import kr.llowa.server.common.BaseTimeEntity;
import kr.llowa.server.common.HtmlSanitizer;
import kr.llowa.server.user.User;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "products")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id")
    private User seller;

    private String title;
    private int price;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String description;

    private String mainImageUrl;
    private boolean priceNegotiable;

    @Enumerated(EnumType.STRING)
    private ShippingType shippingType;

    private Integer standardShipping;
    private boolean directTradeEnabled;
    private String directTradeLocation;
    private String directTradePlace;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    private int viewCount;
    private int favoriteCount;

    public static Product create(User seller, ProductCommand c) {
        Product p = new Product();
        p.seller = seller;
        p.status = ProductStatus.SELLING;
        p.apply(c);
        return p;
    }

    public void update(ProductCommand c) {
        apply(c);
    }

    private void apply(ProductCommand c) {
        this.title = c.title();
        this.price = c.price();
        this.description = HtmlSanitizer.sanitize(c.description());
        this.mainImageUrl = c.mainImageUrl();
        this.priceNegotiable = c.priceNegotiable();
        this.shippingType = c.shippingType();
        // 배송비 포함이면 별도 배송비는 의미가 없으므로 저장하지 않는다
        this.standardShipping = c.shippingType() == ShippingType.SEPARATE ? c.standardShipping() : null;
        this.directTradeEnabled = c.directTradeEnabled();
        this.directTradeLocation = c.directTradeEnabled() ? c.directTradeLocation() : null;
        this.directTradePlace = c.directTradeEnabled() ? c.directTradePlace() : null;
    }

    public void changeStatus(ProductStatus status) {
        this.status = status;
    }

    public boolean isOwnedBy(String uuid) {
        return seller.getUuid().equals(uuid);
    }

    /** 목록 카드 배지(프론트 BadgeLabelSchema). */
    public List<String> badges() {
        List<String> badges = new ArrayList<>();
        if (priceNegotiable) badges.add("거래제안가능");
        if (shippingType == ShippingType.INCLUDED) badges.add("배송비포함");
        if (directTradeEnabled) badges.add("직거래가능");
        return badges;
    }

    public String deliveryMethod() {
        return directTradeEnabled ? "택배 또는 직거래" : "택배";
    }

    public record ProductCommand(String title, int price, String description, String mainImageUrl,
            boolean priceNegotiable, ShippingType shippingType, Integer standardShipping, boolean directTradeEnabled,
            String directTradeLocation, String directTradePlace) {
    }
}
