package kr.llowa.server.chat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import kr.llowa.server.chat.ChatDtos.Message;
import kr.llowa.server.chat.ChatDtos.Resolve;
import kr.llowa.server.chat.ChatDtos.RoomCreated;
import kr.llowa.server.chat.ChatDtos.RoomDetail;
import kr.llowa.server.chat.ChatDtos.RoomSummary;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.product.Product;
import kr.llowa.server.product.ProductRepository;
import kr.llowa.server.product.ProductStatus;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ChatService {

    static final int PAGE_SIZE = 50;
    static final int MAX_MESSAGE_LENGTH = 1000;

    private final ChatRoomRepository roomRepository;
    private final ChatMessageRepository messageRepository;
    private final ProductRepository productRepository;
    private final UserService userService;
    private final Clock clock;
    private final TransactionTemplate tx;

    public ChatService(ChatRoomRepository roomRepository, ChatMessageRepository messageRepository,
            ProductRepository productRepository, UserService userService, Clock clock,
            PlatformTransactionManager txManager) {
        this.roomRepository = roomRepository;
        this.messageRepository = messageRepository;
        this.productRepository = productRepository;
        this.userService = userService;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
    }

    /**
     * 구매자가 "채팅하기"를 누르면 방을 만든다. 이미 있으면 그 방을 돌려준다(멱등).
     * 요청 본문의 buyerUuid는 인증된 회원과 같아야 하고, sellerUuid는 실제 상품 판매자여야 한다.
     * 더블 클릭처럼 같은 방이 동시에 만들어지면 유니크 제약(product_id, buyer_id)에 걸린 쪽이
     * 새 트랜잭션에서 한 번 더 시도해 이미 만들어진 방을 돌려준다. 바깥에 트랜잭션을 두지 않는 이유는
     * MySQL REPEATABLE READ에서 같은 트랜잭션 안의 재조회는 다른 요청이 커밋한 행을 보지 못하기 때문이다.
     */
    public RoomCreated create(String me, long productId, String buyerUuid, String sellerUuid) {
        try {
            return tx.execute(s -> createOrRejoin(me, productId, buyerUuid, sellerUuid));
        } catch (DataIntegrityViolationException e) {
            return tx.execute(s -> createOrRejoin(me, productId, buyerUuid, sellerUuid));
        }
    }

    private RoomCreated createOrRejoin(String me, long productId, String buyerUuid, String sellerUuid) {
        if (!me.equals(buyerUuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Product product = productRepository.findWithSellerByIdAndStatusNot(productId, ProductStatus.DELETED)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
        if (!product.getSeller().getUuid().equals(sellerUuid)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (product.isOwnedBy(me)) {
            throw new BusinessException(ErrorCode.CANNOT_CHAT_WITH_SELF);
        }
        User buyer = userService.getActive(me);
        ChatRoom room = roomRepository.findByProductAndBuyer(product, buyer).orElse(null);
        if (room == null) {
            room = roomRepository.saveAndFlush(new ChatRoom(product, buyer));
        } else {
            room.rejoin(me);
        }
        return RoomCreated.of(room);
    }

    @Transactional(readOnly = true)
    public Resolve resolve(String me, long productId, String buyerUuid, String sellerUuid) {
        if (!me.equals(buyerUuid) && !me.equals(sellerUuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
        User buyer = userService.getActive(buyerUuid);
        return roomRepository.findByProductAndBuyer(product, buyer)
                .filter(r -> r.getSeller().getUuid().equals(sellerUuid))
                .map(r -> new Resolve(true, r.getId()))
                .orElse(new Resolve(false, null));
    }

    @Transactional(readOnly = true)
    public List<RoomSummary> list(String me) {
        User user = userService.getActive(me);
        List<ChatRoom> rooms = roomRepository.findVisibleRooms(user);
        if (rooms.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rooms.stream().map(ChatRoom::getId).toList();
        Map<Long, ChatMessage> last = messageRepository.findLastMessages(ids).stream()
                .collect(Collectors.toMap(m -> m.getRoom().getId(), Function.identity()));
        Map<Long, Long> unread = new HashMap<>();
        for (Object[] row : messageRepository.countUnread(ids, user)) {
            unread.put((Long) row[0], (Long) row[1]);
        }
        return rooms.stream().map(r -> {
            User o = r.opponentOf(me);
            ChatMessage m = last.get(r.getId());
            return new RoomSummary(r.getId(), ChatDtos.nickname(o), o.getProfileImageUri(),
                    r.getProduct().getMainImageUrl(), r.getProduct().getTitle(),
                    m == null ? null : m.getMessage(), m == null ? null : m.getType(),
                    unread.getOrDefault(r.getId(), 0L));
        }).toList();
    }

    @Transactional(readOnly = true)
    public RoomDetail detail(String me, long roomId) {
        return RoomDetail.of(getParticipating(me, roomId), me);
    }

    @Transactional
    public void leave(String me, long roomId) {
        getParticipating(me, roomId).leave(me);
    }

    /** 오래된 메시지 → 최신 메시지 순(화면 위에서 아래). before(메시지 id) 이전 50개씩. */
    @Transactional(readOnly = true)
    public List<Message> messages(String me, long roomId, Long before) {
        ChatRoom room = getParticipating(me, roomId);
        List<Message> page = new java.util.ArrayList<>(messageRepository
                .findPage(room, before == null ? Long.MAX_VALUE : before, PageRequest.of(0, PAGE_SIZE))
                .stream().map(Message::of).toList());
        java.util.Collections.reverse(page);
        return page;
    }

    @Transactional
    public int markRead(String me, long roomId) {
        ChatRoom room = getParticipating(me, roomId);
        return messageRepository.markRead(room, userService.getActive(me));
    }

    @Transactional
    public SentMessage send(String me, long roomId, String text, MessageType type) {
        if (type == null || text == null || text.isBlank() || text.length() > MAX_MESSAGE_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (type == MessageType.IMAGE && !text.matches("https?://\\S+")) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        ChatRoom room = getParticipating(me, roomId);
        LocalDateTime now = LocalDateTime.now(clock);
        ChatMessage saved = messageRepository.save(new ChatMessage(room, userService.getActive(me), text, type, now));
        room.onMessage(now);
        return new SentMessage(Message.of(saved), room.getBuyer().getUuid(), room.getSeller().getUuid());
    }

    /** STOMP 구독 권한 확인용. */
    @Transactional(readOnly = true)
    public boolean isParticipant(String uuid, long roomId) {
        return roomRepository.findDetailById(roomId).map(r -> r.isParticipant(uuid)).orElse(false);
    }

    private ChatRoom getParticipating(String me, long roomId) {
        ChatRoom room = roomRepository.findDetailById(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND));
        if (!room.isParticipant(me)) {
            // 남의 방은 존재 여부도 알려 주지 않는다
            throw new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND);
        }
        return room;
    }

    public record SentMessage(Message message, String buyerUuid, String sellerUuid) {
    }
}
