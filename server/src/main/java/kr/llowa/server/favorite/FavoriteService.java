package kr.llowa.server.favorite;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.common.ListLimits;
import kr.llowa.server.event.EventRepository;
import kr.llowa.server.favorite.FavoriteDtos.Action;
import kr.llowa.server.favorite.FavoriteDtos.EventItem;
import kr.llowa.server.favorite.FavoriteDtos.EventList;
import kr.llowa.server.favorite.FavoriteDtos.MeetupItem;
import kr.llowa.server.favorite.FavoriteDtos.MeetupList;
import kr.llowa.server.favorite.FavoriteDtos.ProductItem;
import kr.llowa.server.favorite.FavoriteDtos.ProductList;
import kr.llowa.server.favorite.FavoriteDtos.Status;
import kr.llowa.server.meetup.MeetupRepository;
import kr.llowa.server.product.ProductRepository;
import kr.llowa.server.product.ProductStatus;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import kr.llowa.server.user.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 찜. 경로의 {uuid}는 프론트 호환용이고, 반드시 로그인한 본인이어야 한다.
 * 추가·취소는 멱등이며(이미 찜/이미 취소여도 성공), 상품 찜 수는 실제로 바뀐 경우에만 증감한다.
 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteProductRepository productFavorites;
    private final FavoriteEventRepository eventFavorites;
    private final FavoriteMeetupRepository meetupFavorites;
    private final ProductRepository productRepository;
    private final EventRepository eventRepository;
    private final MeetupRepository meetupRepository;
    private final UserService userService;
    private final Clock clock;

    // ----- 상품 -----

    @Transactional
    public Action addProduct(String me, String uuid, long productId) {
        User user = self(me, uuid);
        productRepository.findForUpdate(productId)
                .filter(p -> p.getStatus() != ProductStatus.DELETED)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
        if (productFavorites.insertIgnore(user.getId(), productId, now()) == 1) {
            productRepository.addFavoriteCount(productId, 1);
        }
        return new Action(true, productFavorites.countByUser(user));
    }

    @Transactional
    public Action removeProduct(String me, String uuid, long productId) {
        User user = self(me, uuid);
        if (productRepository.findForUpdate(productId).isEmpty()) {
            return new Action(true, productFavorites.countByUser(user));
        }
        if (productFavorites.deleteByUserAndTargetId(user, productId) == 1) {
            productRepository.addFavoriteCount(productId, -1);
        }
        return new Action(true, productFavorites.countByUser(user));
    }

    @Transactional(readOnly = true)
    public Status productStatus(String me, String uuid, long productId) {
        return new Status(productFavorites.existsByUserAndTargetId(self(me, uuid), productId));
    }

    @Transactional(readOnly = true)
    public ProductList products(String me, String uuid) {
        var items = productFavorites.findAllWithTarget(self(me, uuid), ListLimits.first()).stream().map(ProductItem::of).toList();
        return new ProductList(items.size(), items);
    }

    // ----- 행사 -----

    @Transactional
    public Action addEvent(String me, String uuid, long eventId) {
        User user = self(me, uuid);
        if (!eventRepository.existsById(eventId)) {
            throw new BusinessException(ErrorCode.EVENT_NOT_FOUND);
        }
        eventFavorites.insertIgnore(user.getId(), eventId, now());
        return new Action(true, eventFavorites.countByUser(user));
    }

    @Transactional
    public Action removeEvent(String me, String uuid, long eventId) {
        User user = self(me, uuid);
        eventFavorites.deleteByUserAndTargetId(user, eventId);
        return new Action(true, eventFavorites.countByUser(user));
    }

    @Transactional(readOnly = true)
    public Status eventStatus(String me, String uuid, long eventId) {
        return new Status(eventFavorites.existsByUserAndTargetId(self(me, uuid), eventId));
    }

    @Transactional(readOnly = true)
    public EventList events(String me, String uuid) {
        LocalDate today = LocalDate.now(clock);
        var items = eventFavorites.findAllWithTarget(self(me, uuid), ListLimits.first()).stream()
                .map(f -> EventItem.of(f, today)).toList();
        return new EventList(items.size(), items);
    }

    // ----- 모임 -----

    @Transactional
    public Action addMeetup(String me, String uuid, long meetupId) {
        User user = self(me, uuid);
        if (!meetupRepository.existsById(meetupId)) {
            throw new BusinessException(ErrorCode.MEETUP_NOT_FOUND);
        }
        meetupFavorites.insertIgnore(user.getId(), meetupId, now());
        return new Action(true, meetupFavorites.countByUser(user));
    }

    @Transactional
    public Action removeMeetup(String me, String uuid, long meetupId) {
        User user = self(me, uuid);
        meetupFavorites.deleteByUserAndTargetId(user, meetupId);
        return new Action(true, meetupFavorites.countByUser(user));
    }

    @Transactional(readOnly = true)
    public Status meetupStatus(String me, String uuid, long meetupId) {
        return new Status(meetupFavorites.existsByUserAndTargetId(self(me, uuid), meetupId));
    }

    @Transactional(readOnly = true)
    public MeetupList meetups(String me, String uuid) {
        LocalDate today = LocalDate.now(clock);
        var items = meetupFavorites.findAllWithTarget(self(me, uuid), ListLimits.first()).stream()
                .map(f -> MeetupItem.of(f, today)).toList();
        return new MeetupList(items.size(), items);
    }

    /** 탈퇴하면 찜을 모두 지우고, 찜했던 상품의 찜 수도 되돌린다(탈퇴 트랜잭션 안에서 실행). */
    @EventListener
    public void onWithdrawn(UserWithdrawnEvent event) {
        User user = event.user();
        productFavorites.decrementCountsFavoritedBy(user.getId());
        productFavorites.deleteAllByUser(user);
        eventFavorites.deleteAllByUser(user);
        meetupFavorites.deleteAllByUser(user);
    }

    private User self(String me, String uuid) {
        if (!me.equals(uuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return userService.getActive(me);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
