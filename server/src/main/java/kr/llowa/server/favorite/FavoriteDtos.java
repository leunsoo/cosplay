package kr.llowa.server.favorite;

import static kr.llowa.server.common.DateTimes.format;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import kr.llowa.server.event.Event;
import kr.llowa.server.event.EventStatus;
import kr.llowa.server.meetup.Meetup;
import kr.llowa.server.meetup.MeetupStatus;
import kr.llowa.server.product.Product;
import kr.llowa.server.product.ProductStatus;

/** src/shared/api/endpoints/favorite-{product,event,meetup}/*.ts 와 1:1. */
public final class FavoriteDtos {

    private FavoriteDtos() {
    }

    /** 상품 찜은 productId를 문자열로 보낸다(add-favorite.ts). */
    public record AddProduct(@NotBlank @Pattern(regexp = "\\d{1,18}") String productId) {
    }

    public record AddEvent(@NotNull @Positive Long eventId) {
    }

    public record AddMeetup(@NotNull @Positive Long meetupId) {
    }

    /** totalCount는 내 찜 개수(해당 종류). */
    public record Action(boolean success, long totalCount) {
    }

    public record Status(boolean isFavorited) {
    }

    public record ProductItem(long productId, String title, int price, String mainImageUrl, String favoritedAt,
            ProductStatus status) {

        static ProductItem of(FavoriteProduct f) {
            Product p = f.getProduct();
            return new ProductItem(p.getId(), p.getTitle(), p.getPrice(), p.getMainImageUrl(),
                    format(f.getCreatedAt()), p.getStatus());
        }
    }

    public record ProductList(long totalCount, List<ProductItem> products) {
    }

    public record EventItem(long eventId, String title, String thumbnailUrl, String startDate, String endDate,
            String location, int price, EventStatus status, String category, String favoritedAt) {

        static EventItem of(FavoriteEvent f, LocalDate today) {
            Event e = f.getEvent();
            return new EventItem(e.getId(), e.getTitle(), e.getThumbnailUrl(), e.getStartDate().toString(),
                    e.getEndDate().toString(), e.getLocation(), e.getPrice(), e.statusOn(today), e.getCategory(),
                    format(f.getCreatedAt()));
        }
    }

    public record EventList(long totalCount, List<EventItem> events) {
    }

    public record MeetupItem(long meetupId, String title, String thumbnailUrl, String scheduledAt, String location,
            int maxMembers, int currentMembers, MeetupStatus status, String favoritedAt) {

        static MeetupItem of(FavoriteMeetup f, LocalDate today) {
            Meetup m = f.getMeetup();
            return new MeetupItem(m.getId(), m.getTitle(), Objects.toString(m.getThumbnailUrl(), ""),
                    format(m.getScheduledAt()), m.getLocation(), m.getMaxMembers(), m.getCurrentMembers(),
                    m.statusOn(today), format(f.getCreatedAt()));
        }
    }

    public record MeetupList(long totalCount, List<MeetupItem> meetups) {
    }
}
