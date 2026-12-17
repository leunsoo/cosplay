package kr.llowa.server.meetup;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MeetupRepository extends JpaRepository<Meetup, Long> {

    /** 진행 중: 날짜가 오늘 이후(가까운 순). */
    List<Meetup> findByScheduledAtGreaterThanEqualOrderByScheduledAtAscIdAsc(LocalDateTime startOfToday,
            Pageable pageable);

    /** 종료: 날짜가 오늘 이전(최근 순). */
    List<Meetup> findByScheduledAtLessThanOrderByScheduledAtDescIdDesc(LocalDateTime startOfToday,
            Pageable pageable);

    @EntityGraph(attributePaths = "host")
    Optional<Meetup> findWithHostById(Long id);

    /** 참가·탈퇴는 인원 확인과 증감을 같은 행 잠금 안에서 해 정원 초과를 막는다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Meetup m where m.id = :id")
    Optional<Meetup> findForUpdate(@Param("id") Long id);
}
