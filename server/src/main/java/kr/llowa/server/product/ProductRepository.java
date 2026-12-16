package kr.llowa.server.product;

import java.util.List;
import java.util.Optional;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
