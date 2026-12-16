package kr.llowa.server.groupchat;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "group_chat_rooms")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupChatRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private GroupTargetType targetType;

    private Long targetId;
    private LocalDateTime createdAt;

    public GroupChatRoom(GroupTargetType targetType, Long targetId, LocalDateTime createdAt) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.createdAt = createdAt;
    }
}
