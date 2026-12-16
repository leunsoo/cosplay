package kr.llowa.server.user;

import jakarta.validation.Valid;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.storage.UploadUrlIssuer;
import kr.llowa.server.storage.UploadUrlIssuer.UploadUrl;
import kr.llowa.server.user.UserDtos.ProfileImageUploadUrlRequest;
import kr.llowa.server.user.UserDtos.UpdateProfileRequest;
import kr.llowa.server.user.UserDtos.UserProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user")
public class UserController {

    private final UserService userService;
    private final UploadUrlIssuer uploadUrlIssuer;

    @GetMapping("/{uuid}")
    public ApiResponse<UserProfile> getProfile(@AuthenticationPrincipal AuthUser me, @PathVariable String uuid) {
        return ApiResponse.success(userService.getProfile(me.uuid(), uuid));
    }

    @PatchMapping
    public ApiResponse<Void> update(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UpdateProfileRequest req) {
        userService.updateProfile(me.uuid(), req);
        return ApiResponse.success(null);
    }

    @PostMapping("/profile-image-upload-url")
    public ApiResponse<UploadUrl> profileImageUploadUrl(@AuthenticationPrincipal AuthUser me,
            @Valid @RequestBody ProfileImageUploadUrlRequest req) {
        return ApiResponse.success(uploadUrlIssuer.issue("profile", req.filename()));
    }
}
