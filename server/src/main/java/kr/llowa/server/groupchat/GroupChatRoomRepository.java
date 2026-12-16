package kr.llowa.server.groupchat;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GroupChatRoomRepository extends JpaRepository<GroupChatRoom, Long> {

    Optional<GroupChatRoom> findByTargetTypeAndTargetId(GroupTargetType targetType, Long targetId);

    void deleteByTargetTypeAndTargetId(GroupTargetType targetType, Long targetId);
}
