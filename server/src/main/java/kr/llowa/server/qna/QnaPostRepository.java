package kr.llowa.server.qna;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QnaPostRepository extends JpaRepository<QnaPost, Long> {

    @EntityGraph(attributePaths = "author")
    List<QnaPost> findAllByOrderByIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = "author")
    Optional<QnaPost> findWithAuthorById(Long id);
}
