package kr.llowa.server.user;

/** OAuth 로그인 직후는 TEMP, 회원가입(추가 정보 입력)을 마치면 MEMBER. JWT에는 ROLE_ 접두사를 붙여 담는다. */
public enum Role {
    TEMP, MEMBER, ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}
