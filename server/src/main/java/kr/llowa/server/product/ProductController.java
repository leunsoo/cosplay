package kr.llowa.server.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.stream.IntStream;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.product.ProductDtos.Created;
import kr.llowa.server.product.ProductDtos.Deleted;
import kr.llowa.server.product.ProductDtos.ProductDetailResponse;
import kr.llowa.server.product.ProductDtos.ProductPage;
import kr.llowa.server.product.ProductDtos.ProductRequest;
import kr.llowa.server.product.ProductDtos.StatusChanged;
import kr.llowa.server.product.ProductDtos.StatusRequest;
import kr.llowa.server.product.ProductDtos.Updated;
import kr.llowa.server.product.ProductDtos.UploadUrls;
import kr.llowa.server.product.ProductDtos.UploadUrlsRequest;
import kr.llowa.server.storage.UploadUrlIssuer;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 프론트는 일부 요청에 ?uuid= 를 붙여 보내지만(과거 API 형태), 서버는 그 값을 믿지 않고 JWT의 회원으로만 권한을 판단한다.
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService productService;
    private final UploadUrlIssuer uploadUrlIssuer;
    private final ApplicationEventPublisher events;

    @GetMapping
    public ApiResponse<ProductPage> list(@RequestParam(defaultValue = "1") @Min(1) @Max(10_000) int page) {
        return ApiResponse.success(productService.list(page));
    }

    /** 검색은 누구나 가능. 로그인 상태(토큰이 있으면)로 첫 페이지를 검색하면 최근 검색어로 남긴다. */
    @GetMapping("/search")
    public ApiResponse<ProductPage> search(@AuthenticationPrincipal AuthUser me,
            @RequestParam @NotBlank @Size(max = 50) String keyword,
            @RequestParam(defaultValue = "1") @Min(1) @Max(10_000) int page) {
        if (me != null && page == 1) {
            events.publishEvent(new ProductSearchedEvent(me.uuid(), keyword));
        }
        return ApiResponse.success(productService.search(keyword, page));
    }

    @GetMapping("/{productId}")
    public ApiResponse<ProductDetailResponse> detail(@PathVariable long productId) {
        return ApiResponse.success(productService.detail(productId));
    }

    @PostMapping
    public ApiResponse<Created> create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ProductRequest req) {
        return ApiResponse.success(productService.create(me.uuid(), req));
    }

    @PutMapping("/{productId}")
    public ApiResponse<Updated> update(@AuthenticationPrincipal AuthUser me, @PathVariable long productId,
            @Valid @RequestBody ProductRequest req) {
        return ApiResponse.success(productService.update(me.uuid(), productId, req));
    }

    @PatchMapping("/{productId}/status")
    public ApiResponse<StatusChanged> changeStatus(@AuthenticationPrincipal AuthUser me, @PathVariable long productId,
            @Valid @RequestBody StatusRequest req) {
        return ApiResponse.success(productService.changeStatus(me.uuid(), productId,
                ProductStatus.valueOf(req.status())));
    }

    @DeleteMapping("/{productId}")
    public ApiResponse<Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable long productId) {
        return ApiResponse.success(productService.delete(me.uuid(), productId));
    }

    @PostMapping("/upload-urls")
    public ApiResponse<UploadUrls> uploadUrls(@Valid @RequestBody UploadUrlsRequest req) {
        return ApiResponse.success(new UploadUrls(IntStream.range(0, req.imageCount())
                .mapToObj(i -> uploadUrlIssuer.issue("product", req.imageType()))
                .toList()));
    }
}
