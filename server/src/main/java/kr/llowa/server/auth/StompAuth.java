package kr.llowa.server.auth;

import java.security.Principal;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.user.Role;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/** STOMP 세션의 Principal(CONNECT 때 JWT로 설정)에서 회원을 꺼낸다. */
public final class StompAuth {

    private StompAuth() {
    }

    public static AuthUser userOf(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof AuthUser user) {
            return user;
        }
        return null;
    }

    public static AuthUser requireMember(Principal principal) {
        AuthUser user = userOf(principal);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (user.role() == Role.TEMP) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return user;
    }
}
