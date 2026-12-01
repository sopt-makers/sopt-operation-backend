package org.sopt.makers.operation.notice.domain;

import static lombok.AccessLevel.PROTECTED;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 공지 이미지. 공지에 딸린 값이라 별도 ID 없이 notice_images(notice_id, display_order)에 저장한다.
 * 이미지별 정보(크기 등)가 필요해지면 여기에 필드를 더한다.
 * Hibernate 6.1은 record를 @Embeddable로 쓸 수 없어 클래스로 둔다.
 */
@Getter
@Embeddable
@EqualsAndHashCode
@NoArgsConstructor(access = PROTECTED)
public class NoticeImage {

    @Column(name = "url", nullable = false, columnDefinition = "TEXT")
    private String url;

    static NoticeImage of(String url) {
        NoticeImage image = new NoticeImage();
        image.url = url;
        return image;
    }
}
