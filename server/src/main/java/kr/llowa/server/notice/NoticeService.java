package kr.llowa.server.notice;

import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NoticeService {

    private final NoticeRepository noticeRepository;

    public record NoticeSummary(long id, String title, boolean isImportant, long viewCount, String createdAt) {

        static NoticeSummary of(Notice n) {
            return new NoticeSummary(n.getId(), n.getTitle(), n.isImportant(), n.getViewCount(),
                    n.getCreatedAt().toString());
        }
    }

    public record NoticeDetail(long id, String title, boolean isImportant, long viewCount, String createdAt,
                               String content) {

        static NoticeDetail of(Notice n) {
            return new NoticeDetail(n.getId(), n.getTitle(), n.isImportant(), n.getViewCount(),
                    n.getCreatedAt().toString(), n.getContent());
        }
    }

    @Transactional(readOnly = true)
    public List<NoticeSummary> getNotices() {
        return noticeRepository.findAllByOrderByImportantDescCreatedAtDesc().stream()
                .map(NoticeSummary::of).toList();
    }

    @Transactional
    public NoticeDetail getNotice(long id) {
        if (noticeRepository.increaseViewCount(id) == 0) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        return noticeRepository.findById(id).map(NoticeDetail::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));
    }
}
