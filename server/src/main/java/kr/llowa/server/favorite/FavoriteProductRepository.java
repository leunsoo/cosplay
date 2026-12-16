package kr.llowa.server.favorite;

import java.time.LocalDateTime;
import java.util.List;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteProductRepository extends JpaRepository<FavoriteProduct, Long> {

    /** 이미 찜했으면 아무것도 하지 않고 0을 돌려준다(같은 요청이 동시에 와도 한 건만 들어감). */
    @Modifying
    @Query(value = "INSERT IGNORE INTO favorite_products (user_id, product_id, created_at) VALUES (:userId, :targetId, :now)",
            nativeQuery = true)
    int insertIgnore(@Param("userId") long userId, @Param("targetId") long targetId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("DELETE FROM FavoriteProduct f WHERE f.user = :user AND f.product.id = :targetId")
    int deleteByUserAndTargetId(@Param("user") User user, @Param("targetId") long targetId);

    @Query("SELECT COUNT(f) > 0 FROM FavoriteProduct f WHERE f.user = :user AND f.product.id = :targetId")
    boolean existsByUserAndTargetId(@Param("user") User user, @Param("targetId") long targetId);

    long countByUser(User user);

    @Query("SELECT f FROM FavoriteProduct f JOIN FETCH f.product WHERE f.user = :user ORDER BY f.createdAt DESC, f.id DESC")
    List<FavoriteProduct> findAllWithTarget(@Param("user") User user, Pageable pageable);

    @Modifying
    @Query("DELETE FROM FavoriteProduct f WHERE f.user = :user")
    int deleteAllByUser(@Param("user") User user);

    /** 탈퇴 시 찜을 지우기 전에, 찜했던 상품들의 찜 수를 1씩 줄인다. */
    @Modifying
    @Query(value = "UPDATE products SET favorite_count = favorite_count - 1 WHERE favorite_count > 0 AND id IN "
            + "(SELECT product_id FROM favorite_products WHERE user_id = :userId)", nativeQuery = true)
    int decrementCountsFavoritedBy(@Param("userId") long userId);
}
