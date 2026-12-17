package kr.llowa.server.groupchat;

/** 그룹 채팅 대상. URL·STOMP 경로의 접두사(events / meetups)와 응답의 ID 필드명(eventId / meetupId)을 정한다. */
public enum GroupTargetType {
    EVENT("events"), MEETUP("meetups");

    private final String path;

    GroupTargetType(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    public static GroupTargetType fromPath(String path) {
        for (GroupTargetType t : values()) {
            if (t.path.equals(path)) return t;
        }
        throw new IllegalArgumentException(path);
    }

    public String roomTopic(long targetId) {
        return "/topic/" + path + "." + targetId + ".chat";
    }

    public String activeTopic(long targetId) {
        return roomTopic(targetId) + ".active";
    }
}
