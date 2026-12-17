package kr.llowa.server.event;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findAllByOrderByStartDateAsc();

    @Query("select e from Event e where e.startDate > :today order by e.startDate asc")
    List<Event> findUpcoming(@Param("today") LocalDate today);

    @Query("select e from Event e where e.startDate <= :today and e.endDate >= :today order by e.startDate asc")
    List<Event> findOngoing(@Param("today") LocalDate today);

    @Query("select e from Event e where e.endDate < :today order by e.startDate desc")
    List<Event> findClosed(@Param("today") LocalDate today);
}
