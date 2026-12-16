package kr.llowa.server.event;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.event.EventDtos.EventDetail;
import kr.llowa.server.event.EventDtos.EventSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventService {

    private final EventRepository eventRepository;
    private final Clock clock;

    public List<EventSummary> getEvents(EventStatusFilter filter) {
        LocalDate today = LocalDate.now(clock);
        List<Event> events = switch (filter) {
            case ALL -> eventRepository.findAllByOrderByStartDateAsc();
            case UPCOMING -> eventRepository.findUpcoming(today);
            case ONGOING -> eventRepository.findOngoing(today);
            case CLOSED -> eventRepository.findClosed(today);
        };
        return events.stream().map(e -> EventSummary.of(e, today)).toList();
    }

    public EventDetail getEvent(long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
        return EventDetail.of(event, LocalDate.now(clock));
    }
}
