package kr.llowa.server.product;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.product.ProductDtos.ProductPage;
import kr.llowa.server.product.ProductDtos.SellerProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 판매자 상점 페이지: get-seller-profile.ts, get-seller-products.ts */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/sellers")
public class SellerController {

    private final ProductService productService;

    @GetMapping("/{sellerUuid}")
    public ApiResponse<SellerProfile> profile(@PathVariable String sellerUuid) {
        return ApiResponse.success(productService.sellerProfile(sellerUuid));
    }

    @GetMapping("/{sellerUuid}/products")
    public ApiResponse<ProductPage> products(@PathVariable String sellerUuid,
            @RequestParam(defaultValue = "1") @Min(1) @Max(10_000) int page,
            @RequestParam(defaultValue = "8") @Min(1) @Max(50) int size) {
        return ApiResponse.success(productService.sellerProducts(sellerUuid, page, size));
    }
}
