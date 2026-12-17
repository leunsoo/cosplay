package kr.llowa.server.favorite;

import java.time.LocalDateTime;
import java.util.List;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteMeetupRepository extends JpaRepository<FavoriteMeetup, Long> {

    /** 이미 찜했으면 아무것도 하지 않고 0을 돌려준다(같은 요청이 동시에 와도 한 건만 들어감). */
    @Modifying
    @Query(value = "INSERT IGNORE INTO favorite_meetups (user_id, meetup_id, created_at) VALUES (:userId, :targetId, :now)",
            nativeQuery = true)
    int insertIgnore(@Param("userId") long userId, @Param("targetId") long targetId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("DELETE FROM FavoriteMeetup f WHERE f.user = :user AND f.meetup.id = :targetId")
    int deleteByUserAndTargetId(@Param("user") User user, @Param("targetId") long targetId);

    @Query("SELECT COUNT(f) > 0 FROM FavoriteMeetup f WHERE f.user = :user AND f.meetup.id = :targetId")
    boolean existsByUserAndTargetId(@Param("user") User user, @Param("targetId") long targetId);

    long countByUser(User user);

    @Query("SELECT f FROM FavoriteMeetup f JOIN FETCH f.meetup WHERE f.user = :user ORDER BY f.createdAt DESC, f.id DESC")
    List<FavoriteMeetup> findAllWithTarget(@Param("user") User user, Pageable pageable);

    @Modifying
    @Query("DELETE FROM FavoriteMeetup f WHERE f.user = :user")
    int deleteAllByUser(@Param("user") User user);
}
