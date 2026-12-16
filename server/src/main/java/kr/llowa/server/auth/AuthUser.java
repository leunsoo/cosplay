package kr.llowa.server.auth;

import kr.llowa.server.user.Role;

/** JWT에서 꺼낸 인증 주체. 컨트롤러에서 @AuthenticationPrincipal AuthUser 로 받는다. */
public record AuthUser(String uuid, Role role) {
}
