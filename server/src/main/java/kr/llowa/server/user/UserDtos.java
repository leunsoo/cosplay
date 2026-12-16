package kr.llowa.server.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 프론트 src/shared/api/endpoints/user/*.ts 의 요청/응답 모양. */
public final class UserDtos {

    private UserDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 30) String nickname,
            @NotBlank @Size(max = 30) String name,
            @NotNull Gender gender,
            @NotBlank @Size(max = 20) String phone,
            @NotBlank @Size(max = 10) String birthDate,
            @NotBlank @Email @Size(max = 100) String email,
            @Size(max = 500) String profileImageUri,
            @Size(max = 500) String introduction) {
    }

    public record UpdateProfileRequest(
            @NotBlank String uuid,
            @NotBlank @Size(max = 30) String nickname,
            @Size(max = 30) String name,
            Gender gender,
            @Size(max = 20) String phone,
            @Size(max = 10) String birthDate,
            @Email @Size(max = 100) String email,
            @Size(max = 500) String profileImageUri,
            @Size(max = 500) String introduction,
            @Size(max = 300) String socialLink,
            boolean removeProfileImage) {
    }

    public record UnregisterRequest(@NotBlank String uuid) {
    }

    public record ProfileImageUploadUrlRequest(@NotBlank @Size(max = 200) String filename) {
    }

    /** 본인 조회면 전체, 다른 회원이면 공개 필드(닉네임·사진·소개·링크)만 채운다. */
    public record UserProfile(String uuid, String nickname, String name, Gender gender, String phone,
            String birthDate, String email, String profileImageUri, String introduction, String socialLink) {

        static UserProfile full(User u) {
            return new UserProfile(u.getUuid(), u.getNickname(), u.getName(), u.getGender(), u.getPhone(),
                    u.getBirthDate(), u.getEmail(), u.getProfileImageUri(), u.getIntroduction(), u.getSocialLink());
        }

        static UserProfile publicOnly(User u) {
            return new UserProfile(u.getUuid(), u.getNickname(), null, null, null, null, null,
                    u.getProfileImageUri(), u.getIntroduction(), u.getSocialLink());
        }
    }
}
