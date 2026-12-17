package kr.llowa.server.banner;

import java.util.List;
import kr.llowa.server.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/banners")
public class BannerController {

    private final BannerRepository bannerRepository;

    public record BannerResponse(long id, int displayOrder, String imageUrl, String linkUrl, String title,
                                 String description, long eventId, String createdAt, String updatedAt) {

        static BannerResponse of(Banner b) {
            return new BannerResponse(b.getId(), b.getDisplayOrder(), b.getImageUrl(), b.getLinkUrl(),
                    b.getTitle(), b.getDescription(), b.getEventId(),
                    b.getCreatedAt().toString(), b.getUpdatedAt().toString());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<BannerResponse>> getBanners() {
        return ApiResponse.success(
                bannerRepository.findAllByOrderByDisplayOrderAsc().stream().map(BannerResponse::of).toList());
    }
}
