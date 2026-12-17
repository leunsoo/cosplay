package kr.llowa.server.qna;

import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.common.ListLimits;
import kr.llowa.server.qna.QnaDtos.CreateRequest;
import kr.llowa.server.qna.QnaDtos.Detail;
import kr.llowa.server.qna.QnaDtos.Summary;
import kr.llowa.server.qna.QnaDtos.UpdateRequest;
import kr.llowa.server.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 목록·상세는 누구나, 작성은 회원, 수정·삭제는 작성자만. 본문은 프론트가 텍스트로 렌더링하므로 HTML 정리는 하지 않는다. */
@Service
@RequiredArgsConstructor
public class QnaService {

    private final QnaPostRepository qnaRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public List<Summary> list() {
        return qnaRepository.findAllByOrderByIdDesc(ListLimits.first()).stream().map(Summary::of).toList();
    }

    @Transactional(readOnly = true)
    public Detail detail(long id) {
        return Detail.of(get(id));
    }

    @Transactional
    public long create(String me, CreateRequest req) {
        return qnaRepository.save(new QnaPost(userService.getActive(me), req.title().strip(),
                req.content().strip())).getId();
    }

    @Transactional
    public long update(String me, UpdateRequest req) {
        QnaPost post = owned(me, req.id());
        post.edit(req.title().strip(), req.content().strip());
        return post.getId();
    }

    @Transactional
    public long delete(String me, long id) {
        qnaRepository.delete(owned(me, id));
        return id;
    }

    private QnaPost owned(String me, long id) {
        QnaPost post = get(id);
        if (!post.isWrittenBy(me)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return post;
    }

    private QnaPost get(long id) {
        return qnaRepository.findWithAuthorById(id).orElseThrow(() -> new BusinessException(ErrorCode.QNA_NOT_FOUND));
    }
}
