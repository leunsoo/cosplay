package kr.llowa.server.groupchat;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GroupChatMessageRepository extends JpaRepository<GroupChatMessage, Long> {

    @Query("select m from GroupChatMessage m join fetch m.sender where m.room = :room and m.id < :before order by m.id desc")
    List<GroupChatMessage> findPage(@Param("room") GroupChatRoom room, @Param("before") long before, Pageable pageable);
}
