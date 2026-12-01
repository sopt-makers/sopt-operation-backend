package org.sopt.makers.operation.notice.domain;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.GenerationType.IDENTITY;
import static lombok.AccessLevel.PROTECTED;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_IMAGE_COUNT;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_LINK;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.exception.NoticeException;
import org.hibernate.annotations.ListIndexBase;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 임원진 공지. 앱 알림함에서 눌렀을 때 보이는 본문과 이미지다.
 * 발송 정보(대상, 시각, 푸시 문구)는 {@code alarms}가 {@code notice_id}로 참조한다.
 * 시간 컬럼은 makers-backend와 맞추려고 BaseEntity 대신 created_at/updated_at을 직접 둔다.
 */
@Getter
@Entity
@Table(name = "notices")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = PROTECTED)
public class Notice {
    public static final int MAX_IMAGE_COUNT = 6;

    @Id
    @GeneratedValue(strategy = IDENTITY)
    private Long id;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(STRING)
    @Column(name = "link_type", nullable = false)
    private AlarmLinkType linkType;

    @Column(name = "link_path", columnDefinition = "TEXT")
    private String linkPath;

    /** 보여줄 순서대로. display_order는 1부터 저장한다(makers·이관도 같은 기준). */
    @ElementCollection
    @CollectionTable(name = "notice_images", joinColumns = @JoinColumn(name = "notice_id"))
    @OrderColumn(name = "display_order", nullable = false)
    @ListIndexBase(1)
    private List<NoticeImage> images = new ArrayList<>();

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public static Notice create(
            String title, String content, AlarmLinkType linkType, String linkPath, List<String> imageUrls
    ) {
        Notice notice = new Notice();
        notice.updateContent(title, content, linkType, linkPath);
        notice.replaceImages(imageUrls);
        return notice;
    }

    /**
     * 본문과 이미지를 바꾼다. 빠진 이미지의 S3 파일은 지우지 않는다(삭제 때와 같은 정책).
     * 이미지만 바뀌면 Hibernate가 공지 행을 UPDATE하지 않아 @LastModifiedDate가 갱신되지 않으므로 직접 갱신한다.
     */
    public void update(
            String title, String content, AlarmLinkType linkType, String linkPath, List<String> imageUrls
    ) {
        updateContent(title, content, linkType, linkPath);
        replaceImages(imageUrls);
        this.updatedAt = LocalDateTime.now();
    }

    public void delete(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public boolean isDeleted() {
        return Objects.nonNull(deletedAt);
    }

    public List<String> getImageUrls() {
        return images.stream().map(NoticeImage::getUrl).toList();
    }

    private void updateContent(String title, String content, AlarmLinkType linkType, String linkPath) {
        validateLink(linkType, linkPath);
        this.title = title;
        this.content = content;
        this.linkType = linkType;
        this.linkPath = linkType == AlarmLinkType.NONE ? null : linkPath;
    }

    private void replaceImages(List<String> imageUrls) {
        List<String> newUrls = Objects.isNull(imageUrls) ? List.of() : imageUrls;
        if (newUrls.size() > MAX_IMAGE_COUNT) {
            throw new NoticeException(INVALID_NOTICE_IMAGE_COUNT);
        }
        images.clear();
        newUrls.forEach(url -> images.add(NoticeImage.of(url)));
    }

    private static void validateLink(AlarmLinkType linkType, String linkPath) {
        if (Objects.isNull(linkType)) {
            throw new NoticeException(INVALID_NOTICE_LINK);
        }
        boolean hasLink = Objects.nonNull(linkPath) && !linkPath.isBlank();
        if (linkType != AlarmLinkType.NONE && !hasLink) {
            throw new NoticeException(INVALID_NOTICE_LINK);
        }
    }
}
