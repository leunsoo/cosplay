package kr.llowa.server.chat;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import kr.llowa.server.common.BaseTimeEntity;
import kr.llowa.server.product.Product;
import kr.llowa.server.user.User;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 상품 거래 1:1 채팅방. (상품, 구매자)마다 하나. */
@Getter
@Entity
@Table(name = "chat_rooms")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id")
    private User seller;

    private boolean buyerLeft;
    private boolean sellerLeft;
    private LocalDateTime lastMessageAt;

    public ChatRoom(Product product, User buyer) {
        this.product = product;
        this.buyer = buyer;
        this.seller = product.getSeller();
    }

    public boolean isParticipant(String uuid) {
        return buyer.getUuid().equals(uuid) || seller.getUuid().equals(uuid);
    }

    public User opponentOf(String uuid) {
        return buyer.getUuid().equals(uuid) ? seller : buyer;
    }

    public void leave(String uuid) {
        if (buyer.getUuid().equals(uuid)) buyerLeft = true;
        else sellerLeft = true;
    }

    /** 새 메시지가 오면 나갔던 사람에게도 방이 다시 보인다(중고거래 앱의 일반적인 동작). */
    void onMessage(LocalDateTime at) {
        lastMessageAt = at;
        buyerLeft = false;
        sellerLeft = false;
    }

    /** 다시 채팅하기: 나갔던 사람이 같은 상품으로 채팅을 다시 시작하면 방을 되살린다. */
    void rejoin(String uuid) {
        if (buyer.getUuid().equals(uuid)) buyerLeft = false;
        else if (seller.getUuid().equals(uuid)) sellerLeft = false;
    }
}
