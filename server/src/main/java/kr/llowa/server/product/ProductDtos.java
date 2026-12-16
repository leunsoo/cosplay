package kr.llowa.server.product;

import static kr.llowa.server.common.DateTimes.format;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import kr.llowa.server.common.Pagination;
import kr.llowa.server.product.Product.ProductCommand;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Page;

/** 프론트 src/shared/api/endpoints/product/*.ts, seller/*.ts 의 Zod 스키마와 1:1. */
public final class ProductDtos {

    private ProductDtos() {
    }

    /** create-product.ts / update-product.ts 의 요청 바디(가격 상한은 서버에서 추가로 둔다). */
    public record ProductRequest(
            @NotBlank @Size(max = 20) String title,
            @NotNull @PositiveOrZero @Max(100_000_000) Integer price,
            @NotNull @Size(max = 50_000) String description,
            boolean priceNegotiable,
            @NotNull @Pattern(regexp = "separate|included") String shippingType,
            @NotNull @PositiveOrZero @Max(1_000_000) Integer standardShipping,
            @NotNull @Pattern(regexp = "possible|impossible") String directTradeEnabled,
            @NotNull @Size(max = 100) String directTradeLocation,
            @NotNull @Size(max = 100) String directTradePlace,
            @NotBlank @Size(max = 500) @Pattern(regexp = "https?://.+") String mainImageUrl) {

        ProductCommand toCommand() {
            return new ProductCommand(title, price, description, mainImageUrl, priceNegotiable,
                    ShippingType.fromRequest(shippingType), standardShipping, "possible".equals(directTradeEnabled),
                    directTradeLocation, directTradePlace);
        }
    }

    public record StatusRequest(@NotNull @Pattern(regexp = "SELLING|RESERVED|SOLD") String status) {
    }

    public record UploadUrlsRequest(@NotNull @Pattern(regexp = "main|detail") String imageType,
            @NotNull @Min(1) @Max(10) Integer imageCount) {
    }

    public record UploadUrls(List<kr.llowa.server.storage.UploadUrlIssuer.UploadUrl> uploadUrls) {
    }

    public record Badge(String label) {
    }

    public record ProductCard(long id, String title, int price, String mainImageUrl, String createdAt,
            List<Badge> badges) {

        static ProductCard of(Product p) {
            return new ProductCard(p.getId(), p.getTitle(), p.getPrice(), p.getMainImageUrl(),
                    format(p.getCreatedAt()), p.badges().stream().map(Badge::new).toList());
        }
    }

    public record ProductPage(List<ProductCard> products, Pagination pagination) {

        static ProductPage of(Page<Product> page) {
            return new ProductPage(page.map(ProductCard::of).getContent(), Pagination.of(page));
        }
    }

    public record ProductDetail(long id, String title, int price, String description, String mainImageUrl,
            String status, String shippingType, Integer standardShipping, boolean economyShippingAvailable,
            Boolean directTradeEnabled, String directTradeLocation, String directTradePlace,
            boolean priceNegotiable, int viewCount, int favoriteCount, String deliveryMethod, String createdAt) {

        static ProductDetail of(Product p) {
            return new ProductDetail(p.getId(), p.getTitle(), p.getPrice(), p.getDescription(), p.getMainImageUrl(),
                    p.getStatus().name(), p.getShippingType().name(), p.getStandardShipping(), false,
                    p.isDirectTradeEnabled(), p.getDirectTradeLocation(), p.getDirectTradePlace(),
                    p.isPriceNegotiable(), p.getViewCount(), p.getFavoriteCount(), p.deliveryMethod(),
                    format(p.getCreatedAt()));
        }
    }

    public record Seller(String uuid, String name, String avatar) {

        static Seller of(User u) {
            return new Seller(u.getUuid(), displayName(u), u.getProfileImageUri());
        }
    }

    public record SellerProduct(long id, String title, int price, String mainImageUrl, String createdAt,
            String status) {

        static SellerProduct of(Product p) {
            return new SellerProduct(p.getId(), p.getTitle(), p.getPrice(), p.getMainImageUrl(),
                    format(p.getCreatedAt()), p.getStatus().name());
        }
    }

    public record ProductDetailResponse(ProductDetail product, Seller seller, List<SellerProduct> sellerOtherProducts) {
    }

    public record Created(long id, String title, int price, String status, String createdAt) {
    }

    public record Updated(long id, String title, int price, String status, String updatedAt) {
    }

    public record StatusChanged(long productId, String status, String updatedAt) {
    }

    public record Deleted(long productId, String status) {
    }

    public record SellerProfile(String uuid, String name, String profileImageUrl, String introduction) {

        static SellerProfile of(User u) {
            return new SellerProfile(u.getUuid(), displayName(u), u.getProfileImageUri(), u.getIntroduction());
        }
    }

    /** 탈퇴 회원은 닉네임이 비어 있으므로 표시용 이름을 대신 준다(프론트 스키마가 name.min(1)). */
    static String displayName(User u) {
        return u.getNickname() == null ? "탈퇴한 회원" : u.getNickname();
    }
}
