package kr.llowa.server.favorite;

import jakarta.validation.Valid;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.favorite.FavoriteDtos.Action;
import kr.llowa.server.favorite.FavoriteDtos.AddEvent;
import kr.llowa.server.favorite.FavoriteDtos.AddMeetup;
import kr.llowa.server.favorite.FavoriteDtos.AddProduct;
import kr.llowa.server.favorite.FavoriteDtos.EventList;
import kr.llowa.server.favorite.FavoriteDtos.MeetupList;
import kr.llowa.server.favorite.FavoriteDtos.ProductList;
import kr.llowa.server.favorite.FavoriteDtos.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 프론트 경로가 /users/{uuid}/... 형태라 그대로 받되, {uuid}는 로그인한 본인과 같아야 한다(FavoriteService). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/{uuid}")
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping("/favorites")
    public ApiResponse<ProductList> products(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid) {
        return ApiResponse.success(favoriteService.products(me.uuid(), uuid));
    }

    @PostMapping("/favorites")
    public ApiResponse<Action> addProduct(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @Valid @RequestBody AddProduct req) {
        return ApiResponse.success(favoriteService.addProduct(me.uuid(), uuid, Long.parseLong(req.productId())));
    }

    @DeleteMapping("/favorites/{productId}")
    public ApiResponse<Action> removeProduct(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long productId) {
        return ApiResponse.success(favoriteService.removeProduct(me.uuid(), uuid, productId));
    }

    @GetMapping("/favorites/{productId}/status")
    public ApiResponse<Status> productStatus(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long productId) {
        return ApiResponse.success(favoriteService.productStatus(me.uuid(), uuid, productId));
    }

    @GetMapping("/favorite-events")
    public ApiResponse<EventList> events(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid) {
        return ApiResponse.success(favoriteService.events(me.uuid(), uuid));
    }

    @PostMapping("/favorite-events")
    public ApiResponse<Action> addEvent(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @Valid @RequestBody AddEvent req) {
        return ApiResponse.success(favoriteService.addEvent(me.uuid(), uuid, req.eventId()));
    }

    @DeleteMapping("/favorite-events/{eventId}")
    public ApiResponse<Action> removeEvent(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long eventId) {
        return ApiResponse.success(favoriteService.removeEvent(me.uuid(), uuid, eventId));
    }

    @GetMapping("/favorite-events/{eventId}/status")
    public ApiResponse<Status> eventStatus(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long eventId) {
        return ApiResponse.success(favoriteService.eventStatus(me.uuid(), uuid, eventId));
    }

    @GetMapping("/favorite-meetups")
    public ApiResponse<MeetupList> meetups(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid) {
        return ApiResponse.success(favoriteService.meetups(me.uuid(), uuid));
    }

    @PostMapping("/favorite-meetups")
    public ApiResponse<Action> addMeetup(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @Valid @RequestBody AddMeetup req) {
        return ApiResponse.success(favoriteService.addMeetup(me.uuid(), uuid, req.meetupId()));
    }

    @DeleteMapping("/favorite-meetups/{meetupId}")
    public ApiResponse<Action> removeMeetup(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long meetupId) {
        return ApiResponse.success(favoriteService.removeMeetup(me.uuid(), uuid, meetupId));
    }

    @GetMapping("/favorite-meetups/{meetupId}/status")
    public ApiResponse<Status> meetupStatus(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid,
            @PathVariable long meetupId) {
        return ApiResponse.success(favoriteService.meetupStatus(me.uuid(), uuid, meetupId));
    }
}
