package kr.llowa.server.product;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Page<Product> findByStatusNotOrderByCreatedAtDescIdDesc(ProductStatus status, Pageable pageable);

    /** 제목 부분 일치. 데이터가 커지면 MySQL FULLTEXT(ngram)로 바꾼다(README 참고). */
    @Query("""
            select p from Product p
            where p.status <> kr.llowa.server.product.ProductStatus.DELETED
              and lower(p.title) like lower(concat('%', :keyword, '%')) escape '!'
            order by p.createdAt desc, p.id desc
            """)
    Page<Product> search(@Param("keyword") String escapedKeyword, Pageable pageable);

    @EntityGraph(attributePaths = "seller")
    Optional<Product> findWithSellerByIdAndStatusNot(Long id, ProductStatus status);

    Page<Product> findBySellerAndStatusNotOrderByCreatedAtDescIdDesc(User seller, ProductStatus status,
            Pageable pageable);

    List<Product> findTop3BySellerAndStatusNotAndIdNotOrderByCreatedAtDescIdDesc(User seller, ProductStatus status,
            Long id);

    @Modifying(clearAutomatically = true)
    @Query("update Product p set p.viewCount = p.viewCount + 1 where p.id = :id")
    int increaseViewCount(@Param("id") long id);

    /** 찜 추가·취소가 실제로 반영됐을 때만 호출한다. 읽고 더해 저장하지 않고 한 문장으로 바꿔 동시 요청에도 수가 맞는다. */
    @Modifying(clearAutomatically = true)
    @Query("update Product p set p.favoriteCount = p.favoriteCount + :delta where p.id = :id")
    int addFavoriteCount(@Param("id") long id, @Param("delta") int delta);

    boolean existsByIdAndStatusNot(Long id, ProductStatus status);

    /**
     * 찜 추가·취소 전에 상품 행을 먼저 쓰기 잠금한다. 잠금 없이 "찜 INSERT(FK 검사로 상품 행 공유 잠금) → 찜 수 UPDATE(배타 잠금)"
     * 순서로 가면, 여러 회원이 같은 상품을 동시에 찜할 때 서로의 공유 잠금을 기다리는 데드락이 난다(MySQL에서 재현).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(@Param("id") long id);
}
