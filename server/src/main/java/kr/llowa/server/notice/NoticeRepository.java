package kr.llowa.server.notice;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    List<Notice> findAllByOrderByImportantDescCreatedAtDesc();

    /**
     * 조회수는 "읽고 +1 해서 저장"하면 동시 요청 시 증가분이 유실된다(lost update).
     * DB에서 원자적으로 증가시킨다.
     */
    @Modifying(clearAutomatically = true)
    @Query("update Notice n set n.viewCount = n.viewCount + 1 where n.id = :id")
    int increaseViewCount(@Param("id") long id);
}
