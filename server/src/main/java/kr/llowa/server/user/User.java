package kr.llowa.server.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import kr.llowa.server.common.BaseTimeEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 36)
    private String uuid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OAuthProvider provider;

    private String providerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private String nickname;
    private String name;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    private String phone;
    private String birthDate;
    private String email;
    private String profileImageUri;
    private String introduction;
    private String socialLink;
    private LocalDateTime deletedAt;

    public static User newTemp(OAuthProvider provider, String providerId, String email) {
        User user = new User();
        user.uuid = UUID.randomUUID().toString();
        user.provider = provider;
        user.providerId = providerId;
        user.role = Role.TEMP;
        user.email = email;
        return user;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void register(String nickname, String name, Gender gender, String phone, String birthDate, String email,
            String profileImageUri, String introduction) {
        this.nickname = nickname;
        this.name = name;
        this.gender = gender;
        this.phone = phone;
        this.birthDate = birthDate;
        this.email = email;
        this.profileImageUri = profileImageUri;
        this.introduction = introduction;
        this.role = Role.MEMBER;
    }

    public void updateProfile(String nickname, String name, Gender gender, String phone, String birthDate,
            String email, String profileImageUri, String introduction, String socialLink) {
        this.nickname = nickname;
        if (name != null) this.name = name;
        if (gender != null) this.gender = gender;
        if (phone != null) this.phone = phone;
        if (birthDate != null) this.birthDate = birthDate;
        if (email != null) this.email = email;
        this.profileImageUri = profileImageUri;
        this.introduction = introduction;
        this.socialLink = socialLink;
    }

    /** 탈퇴: 행은 남겨 두되(이후 게시글·채팅 참조용) 개인정보와 소셜 식별자를 지운다. 같은 계정으로 다시 로그인하면 새 회원이 된다. */
    public void withdraw(LocalDateTime now) {
        this.providerId = null;
        this.nickname = null;
        this.name = null;
        this.gender = null;
        this.phone = null;
        this.birthDate = null;
        this.email = null;
        this.profileImageUri = null;
        this.introduction = null;
        this.socialLink = null;
        this.deletedAt = now;
    }
}
