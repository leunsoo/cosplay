package kr.llowa.server.qna;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import kr.llowa.server.common.BaseTimeEntity;
import kr.llowa.server.user.User;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 1:1 문의. 답변(answer)은 운영자가 단다(답변 작성 화면은 아직 없음). */
@Getter
@Entity
@Table(name = "qna_posts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QnaPost extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(length = 2000)
    private String answer;

    private LocalDateTime answeredAt;

    public QnaPost(User author, String title, String content) {
        this.author = author;
        this.title = title;
        this.content = content;
    }

    public void edit(String title, String content) {
        this.title = title;
        this.content = content;
    }

    public boolean isWrittenBy(String uuid) {
        return author.getUuid().equals(uuid);
    }
}
