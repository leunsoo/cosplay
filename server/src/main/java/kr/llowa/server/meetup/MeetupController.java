package kr.llowa.server.meetup;

import jakarta.validation.Valid;
import java.util.List;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.meetup.MeetupDtos.Member;
import kr.llowa.server.meetup.MeetupDtos.MeetupDetail;
import kr.llowa.server.meetup.MeetupDtos.MeetupItem;
import kr.llowa.server.meetup.MeetupDtos.MeetupRequest;
import kr.llowa.server.meetup.MeetupDtos.PresignedUrlRequest;
import kr.llowa.server.storage.UploadUrlIssuer;
import kr.llowa.server.storage.UploadUrlIssuer.UploadUrl;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/meetups")
public class MeetupController {

    private final MeetupService meetupService;
    private final UploadUrlIssuer uploadUrlIssuer;

    @GetMapping
    public ApiResponse<List<MeetupItem>> list(@RequestParam(defaultValue = "ALL") MeetupStatusFilter status) {
        return ApiResponse.success(meetupService.list(status));
    }

    @GetMapping("/{meetupId}")
    public ApiResponse<MeetupDetail> detail(@PathVariable long meetupId) {
        return ApiResponse.success(meetupService.detail(meetupId));
    }

    @GetMapping("/{meetupId}/members")
    public ApiResponse<List<Member>> members(@PathVariable long meetupId) {
        return ApiResponse.success(meetupService.members(meetupId));
    }

    @PostMapping
    public ApiResponse<Long> create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody MeetupRequest req) {
        return ApiResponse.success(meetupService.create(me.uuid(), req));
    }

    @PutMapping("/{meetupId}")
    public ApiResponse<Void> update(@AuthenticationPrincipal AuthUser me, @PathVariable long meetupId,
            @Valid @RequestBody MeetupRequest req) {
        meetupService.update(me.uuid(), meetupId, req);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{meetupId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthUser me, @PathVariable long meetupId) {
        meetupService.delete(me.uuid(), meetupId);
        return ApiResponse.success(null);
    }

    @PostMapping("/{meetupId}/join")
    public ApiResponse<Void> join(@AuthenticationPrincipal AuthUser me, @PathVariable long meetupId) {
        meetupService.join(me.uuid(), meetupId);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{meetupId}/join")
    public ApiResponse<Void> leave(@AuthenticationPrincipal AuthUser me, @PathVariable long meetupId) {
        meetupService.leave(me.uuid(), meetupId);
        return ApiResponse.success(null);
    }

    @PostMapping("/presigned-url")
    public ApiResponse<UploadUrl> presignedUrl(@Valid @RequestBody PresignedUrlRequest req) {
        return ApiResponse.success(uploadUrlIssuer.issue("meetup", req.filename()));
    }
}
