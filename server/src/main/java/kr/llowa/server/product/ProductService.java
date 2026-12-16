package kr.llowa.server.product;

import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.DateTimes;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.product.ProductDtos.Created;
import kr.llowa.server.product.ProductDtos.Deleted;
import kr.llowa.server.product.ProductDtos.ProductDetail;
import kr.llowa.server.product.ProductDtos.ProductDetailResponse;
import kr.llowa.server.product.ProductDtos.ProductPage;
import kr.llowa.server.product.ProductDtos.ProductRequest;
import kr.llowa.server.product.ProductDtos.Seller;
import kr.llowa.server.product.ProductDtos.SellerProduct;
import kr.llowa.server.product.ProductDtos.SellerProfile;
import kr.llowa.server.product.ProductDtos.StatusChanged;
import kr.llowa.server.product.ProductDtos.Updated;
import kr.llowa.server.user.Role;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductService {

    static final int LIST_PAGE_SIZE = 12;
    static final int SEARCH_PAGE_SIZE = 10;
    static final int MAX_PAGE_SIZE = 50;

    private final ProductRepository productRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public ProductPage list(int page) {
        return ProductPage.of(productRepository.findByStatusNotOrderByCreatedAtDescIdDesc(ProductStatus.DELETED,
                PageRequest.of(page - 1, LIST_PAGE_SIZE)));
    }

    @Transactional(readOnly = true)
    public ProductPage search(String keyword, int page) {
        return ProductPage.of(productRepository.search(escapeLike(keyword.trim()),
                PageRequest.of(page - 1, SEARCH_PAGE_SIZE)));
    }

    /** 상세 조회는 조회수를 원자적으로 1 올린 뒤 읽는다. */
    @Transactional
    public ProductDetailResponse detail(long productId) {
        if (productRepository.increaseViewCount(productId) == 0) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        Product p = getVisible(productId);
        List<SellerProduct> others = productRepository
                .findTop3BySellerAndStatusNotAndIdNotOrderByCreatedAtDescIdDesc(p.getSeller(), ProductStatus.DELETED,
                        p.getId())
                .stream().map(SellerProduct::of).toList();
        return new ProductDetailResponse(ProductDetail.of(p), Seller.of(p.getSeller()), others);
    }

    @Transactional
    public Created create(String uuid, ProductRequest req) {
        User seller = userService.getActive(uuid);
        Product p = productRepository.saveAndFlush(Product.create(seller, req.toCommand()));
        return new Created(p.getId(), p.getTitle(), p.getPrice(), p.getStatus().name(),
                DateTimes.format(p.getCreatedAt()));
    }

    @Transactional
    public Updated update(String uuid, long productId, ProductRequest req) {
        Product p = getOwned(uuid, productId);
        p.update(req.toCommand());
        productRepository.flush();
        return new Updated(p.getId(), p.getTitle(), p.getPrice(), p.getStatus().name(),
                DateTimes.format(p.getUpdatedAt()));
    }

    @Transactional
    public StatusChanged changeStatus(String uuid, long productId, ProductStatus status) {
        Product p = getOwned(uuid, productId);
        p.changeStatus(status);
        productRepository.flush();
        return new StatusChanged(p.getId(), p.getStatus().name(), DateTimes.format(p.getUpdatedAt()));
    }

    @Transactional
    public Deleted delete(String uuid, long productId) {
        Product p = getOwned(uuid, productId);
        p.changeStatus(ProductStatus.DELETED);
        return new Deleted(p.getId(), ProductStatus.DELETED.name());
    }

    @Transactional(readOnly = true)
    public SellerProfile sellerProfile(String sellerUuid) {
        return SellerProfile.of(getSeller(sellerUuid));
    }

    /** 회원가입을 마치지 않은(TEMP) 계정은 상점이 없으므로 없는 회원으로 취급한다. */
    private User getSeller(String sellerUuid) {
        User user = userService.getActive(sellerUuid);
        if (user.getRole() == Role.TEMP) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    @Transactional(readOnly = true)
    public ProductPage sellerProducts(String sellerUuid, int page, int size) {
        User seller = getSeller(sellerUuid);
        return ProductPage.of(productRepository.findBySellerAndStatusNotOrderByCreatedAtDescIdDesc(seller,
                ProductStatus.DELETED, PageRequest.of(page - 1, Math.min(size, MAX_PAGE_SIZE))));
    }

    private Product getVisible(long productId) {
        return productRepository.findWithSellerByIdAndStatusNot(productId, ProductStatus.DELETED)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
    }

    private Product getOwned(String uuid, long productId) {
        Product p = getVisible(productId);
        if (!p.isOwnedBy(uuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return p;
    }

    /**
     * LIKE 와일드카드(%, _)를 일반 문자로 취급한다. "100%" 검색이 전체 검색이 되지 않도록.
     * 이스케이프 문자로 백슬래시를 쓰면 MySQL 문자열 리터럴에서 다시 해석되므로 '!'를 쓴다.
     */
    static String escapeLike(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
