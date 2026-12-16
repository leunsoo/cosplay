package kr.llowa.server.qna;

import static kr.llowa.server.common.DateTimes.format;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** src/shared/api/endpoints/qna/*.ts 와 1:1. inquirer는 작성자 닉네임(프론트가 닉네임으로 본인 글을 판별). */
public final class QnaDtos {

    private QnaDtos() {
    }

    public record CreateRequest(@NotBlank @Size(max = 100) String title, @NotBlank @Size(max = 2000) String content) {
    }

    public record UpdateRequest(@NotNull @Positive Long id, @NotBlank @Size(max = 100) String title,
            @NotBlank @Size(max = 2000) String content) {
    }

    public record Summary(long id, String inquirer, String title, boolean isAnswer, String updatedAt) {

        static Summary of(QnaPost q) {
            return new Summary(q.getId(), inquirerOf(q), q.getTitle(), q.getAnswer() != null,
                    format(q.getUpdatedAt()));
        }
    }

    public record Detail(long id, String inquirer, String title, String content, String answer, String answerAt,
            String updatedAt) {

        static Detail of(QnaPost q) {
            return new Detail(q.getId(), inquirerOf(q), q.getTitle(), q.getContent(), q.getAnswer(),
                    q.getAnsweredAt() == null ? null : format(q.getAnsweredAt()), format(q.getUpdatedAt()));
        }
    }

    private static String inquirerOf(QnaPost q) {
        String nickname = q.getAuthor().getNickname();
        return nickname == null ? "탈퇴한 회원" : nickname;
    }
}
