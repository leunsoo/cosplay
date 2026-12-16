package kr.llowa.server.chat;

import java.util.Collection;
import java.util.List;
import kr.llowa.server.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 최신순으로 가져와 서비스에서 뒤집는다. before가 없으면 Long.MAX_VALUE. */
    @Query("select m from ChatMessage m join fetch m.sender where m.room = :room and m.id < :before order by m.id desc")
    List<ChatMessage> findPage(@Param("room") ChatRoom room, @Param("before") long before, Pageable pageable);

    /** 채팅 목록용: 방마다 마지막 메시지(방 개수만큼 쿼리하지 않도록 한 번에). */
    @Query("""
            select m from ChatMessage m
            where m.id in (select max(m2.id) from ChatMessage m2 where m2.room.id in :roomIds group by m2.room.id)
            """)
    List<ChatMessage> findLastMessages(@Param("roomIds") Collection<Long> roomIds);

    @Query("""
            select m.room.id, count(m) from ChatMessage m
            where m.room.id in :roomIds and m.sender <> :reader and m.read = false
            group by m.room.id
            """)
    List<Object[]> countUnread(@Param("roomIds") Collection<Long> roomIds, @Param("reader") User reader);

    @Modifying
    @Query("update ChatMessage m set m.read = true where m.room = :room and m.sender <> :reader and m.read = false")
    int markRead(@Param("room") ChatRoom room, @Param("reader") User reader);
}
