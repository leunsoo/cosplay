package kr.llowa.server.history;

import java.time.LocalDateTime;
import java.util.List;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecentlyViewedRepository extends JpaRepository<RecentlyViewed, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO recently_viewed_products (user_id, product_id, viewed_at) VALUES (:userId, :productId, :now)
            ON DUPLICATE KEY UPDATE viewed_at = :now
            """, nativeQuery = true)
    int upsert(@Param("userId") long userId, @Param("productId") long productId, @Param("now") LocalDateTime now);

    @Query("SELECT r FROM RecentlyViewed r JOIN FETCH r.product WHERE r.user = :user "
            + "ORDER BY r.viewedAt DESC, r.id DESC")
    List<RecentlyViewed> findRecent(@Param("user") User user, Pageable pageable);

    @Query("SELECT r.id FROM RecentlyViewed r WHERE r.user = :user ORDER BY r.viewedAt DESC, r.id DESC")
    List<Long> findIdsNewestFirst(@Param("user") User user, Pageable pageable);

    @Modifying
    @Query("DELETE FROM RecentlyViewed r WHERE r.id IN :ids")
    int deleteByIds(@Param("ids") List<Long> ids);

    @Modifying
    @Query("DELETE FROM RecentlyViewed r WHERE r.user = :user")
    int deleteAllByUser(@Param("user") User user);
}
