package kr.llowa.server.event;

import java.util.List;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.event.EventDtos.EventDetail;
import kr.llowa.server.event.EventDtos.EventSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventService eventService;

    @GetMapping
    public ApiResponse<List<EventSummary>> getEvents(
            @RequestParam(defaultValue = "ALL") EventStatusFilter status) {
        return ApiResponse.success(eventService.getEvents(status));
    }

    @GetMapping("/{eventId}")
    public ApiResponse<EventDetail> getEvent(@PathVariable long eventId) {
        return ApiResponse.success(eventService.getEvent(eventId));
    }
}
