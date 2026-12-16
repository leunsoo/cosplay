package kr.llowa.server.meetup;

import java.util.List;
import java.util.Optional;
import kr.llowa.server.user.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MeetupMemberRepository extends JpaRepository<MeetupMember, Long> {

    @EntityGraph(attributePaths = "user")
    List<MeetupMember> findByMeetupOrderByJoinedAtAscIdAsc(Meetup meetup);

    Optional<MeetupMember> findByMeetupAndUser(Meetup meetup, User user);

    boolean existsByMeetupAndUser(Meetup meetup, User user);
}
