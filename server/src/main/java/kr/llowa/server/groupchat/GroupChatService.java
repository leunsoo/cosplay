package kr.llowa.server.groupchat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.event.EventRepository;
import kr.llowa.server.groupchat.GroupChatDtos.Message;
import kr.llowa.server.groupchat.GroupChatDtos.Room;
import kr.llowa.server.meetup.Meetup;
import kr.llowa.server.meetup.MeetupMemberRepository;
import kr.llowa.server.meetup.MeetupRepository;
import kr.llowa.server.meetup.MeetupStatus;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class GroupChatService {

    static final int MAX_LIMIT = 100;
    static final int MAX_CONTENT_LENGTH = 1000;

    private final GroupChatRoomRepository roomRepository;
    private final GroupChatMessageRepository messageRepository;
    private final EventRepository eventRepository;
    private final MeetupRepository meetupRepository;
    private final MeetupMemberRepository meetupMemberRepository;
    private final UserService userService;
    private final Clock clock;
    private final TransactionTemplate newTx;

    public GroupChatService(GroupChatRoomRepository roomRepository, GroupChatMessageRepository messageRepository,
            EventRepository eventRepository, MeetupRepository meetupRepository,
            MeetupMemberRepository meetupMemberRepository, UserService userService, Clock clock,
            PlatformTransactionManager txManager) {
        this.roomRepository = roomRepository;
        this.messageRepository = messageRepository;
        this.eventRepository = eventRepository;
        this.meetupRepository = meetupRepository;
        this.meetupMemberRepository = meetupMemberRepository;
        this.userService = userService;
        this.clock = clock;
        this.newTx = new TransactionTemplate(txManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** 방은 처음 조회될 때 만든다. 동시에 처음 조회되면 유니크 제약에 걸린 쪽이 만들어진 방을 다시 읽는다. */
    public Room room(GroupTargetType type, long targetId) {
        return Room.of(getOrCreate(type, targetId));
    }

    @Transactional(readOnly = true)
    public List<Message> messages(GroupTargetType type, long targetId, Long before, int limit) {
        requireTarget(type, targetId);
        return roomRepository.findByTargetTypeAndTargetId(type, targetId)
                .map(room -> {
                    List<Message> page = new ArrayList<>(messageRepository
                            .findPage(room, before == null ? Long.MAX_VALUE : before,
                                    PageRequest.of(0, Math.min(Math.max(limit, 1), MAX_LIMIT)))
                            .stream().map(Message::of).toList());
                    Collections.reverse(page);
                    return page;
                })
                .orElse(List.of());
    }

    public Message send(String me, GroupTargetType type, long targetId, String content) {
        if (content == null || content.isBlank() || content.length() > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        GroupChatRoom room = getOrCreate(type, targetId);
        return newTx.execute(status -> {
            User sender = userService.getActive(me);
            if (type == GroupTargetType.MEETUP) {
                requireMeetupMember(targetId, sender);
            }
            GroupChatMessage saved = messageRepository.save(
                    new GroupChatMessage(roomRepository.getReferenceById(room.getId()), sender, content,
                            LocalDateTime.now(clock)));
            return Message.of(saved);
        });
    }

    /** 모임 채팅은 참가자만, 종료된 모임에서는 보낼 수 없다(MeetupGroupChat.tsx의 canSend와 같은 규칙). */
    private void requireMeetupMember(long meetupId, User sender) {
        Meetup meetup = meetupRepository.findById(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
        if (meetup.statusOn(LocalDate.now(clock)) == MeetupStatus.CLOSED) {
            throw new BusinessException(ErrorCode.MEETUP_CLOSED);
        }
        if (!meetupMemberRepository.existsByMeetupAndUser(meetup, sender)) {
            throw new BusinessException(ErrorCode.NOT_MEETUP_MEMBER);
        }
    }

    private GroupChatRoom getOrCreate(GroupTargetType type, long targetId) {
        requireTarget(type, targetId);
        return roomRepository.findByTargetTypeAndTargetId(type, targetId).orElseGet(() -> {
            try {
                return newTx.execute(s -> roomRepository.saveAndFlush(
                        new GroupChatRoom(type, targetId, LocalDateTime.now(clock))));
            } catch (DataIntegrityViolationException e) {
                return roomRepository.findByTargetTypeAndTargetId(type, targetId).orElseThrow();
            }
        });
    }

    private void requireTarget(GroupTargetType type, long targetId) {
        boolean exists = type == GroupTargetType.EVENT ? eventRepository.existsById(targetId)
                : meetupRepository.existsById(targetId);
        if (!exists) {
            throw new BusinessException(type == GroupTargetType.EVENT ? ErrorCode.EVENT_NOT_FOUND
                    : ErrorCode.MEETUP_NOT_FOUND);
        }
    }
}
