package kr.llowa.server.chat;

import java.util.List;
import java.util.Optional;
import kr.llowa.server.product.Product;
import kr.llowa.server.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    Optional<ChatRoom> findByProductAndBuyer(Product product, User buyer);

    @Query("""
            select r from ChatRoom r
            join fetch r.product join fetch r.buyer join fetch r.seller
            where (r.buyer = :user and r.buyerLeft = false) or (r.seller = :user and r.sellerLeft = false)
            order by coalesce(r.lastMessageAt, r.createdAt) desc, r.id desc
            """)
    List<ChatRoom> findVisibleRooms(@Param("user") User user);

    @Query("select r from ChatRoom r join fetch r.product join fetch r.buyer join fetch r.seller where r.id = :id")
    Optional<ChatRoom> findDetailById(@Param("id") Long id);
}
