package kr.llowa.server.history;

import java.time.LocalDateTime;
import java.util.List;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SearchKeywordRepository extends JpaRepository<SearchKeyword, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO search_keywords (user_id, keyword, searched_at) VALUES (:userId, :keyword, :now)
            ON DUPLICATE KEY UPDATE searched_at = :now
            """, nativeQuery = true)
    int upsert(@Param("userId") long userId, @Param("keyword") String keyword, @Param("now") LocalDateTime now);

    @Query("SELECT k FROM SearchKeyword k WHERE k.user = :user ORDER BY k.searchedAt DESC, k.id DESC")
    List<SearchKeyword> findRecent(@Param("user") User user, Pageable pageable);

    @Query("SELECT k.id FROM SearchKeyword k WHERE k.user = :user ORDER BY k.searchedAt DESC, k.id DESC")
    List<Long> findIdsNewestFirst(@Param("user") User user, Pageable pageable);

    @Modifying
    @Query("DELETE FROM SearchKeyword k WHERE k.id IN :ids")
    int deleteByIds(@Param("ids") List<Long> ids);

    @Modifying
    @Query("DELETE FROM SearchKeyword k WHERE k.id = :id AND k.user = :user")
    int deleteOne(@Param("id") long id, @Param("user") User user);

    @Modifying
    @Query("DELETE FROM SearchKeyword k WHERE k.user = :user")
    int deleteAllByUser(@Param("user") User user);
}
