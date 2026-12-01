package org.sopt.makers.operation.notice.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.exception.NoticeException;

class NoticeTest {

    private static final String IMAGE_A = "https://bucket/notice-images/a.png";
    private static final String IMAGE_B = "https://bucket/notice-images/b.png";
    private static final String IMAGE_C = "https://bucket/notice-images/c.png";

    @Test
    void 이미지는_보낸_순서를_유지한다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_B, IMAGE_A));

        assertThat(notice.getImageUrls()).containsExactly(IMAGE_B, IMAGE_A);
    }

    @Test
    void 이미지는_6장까지만_첨부할_수_있다() {
        List<String> sevenImages = List.of("1", "2", "3", "4", "5", "6", "7");

        assertThatThrownBy(() -> Notice.create("제목", "본문", AlarmLinkType.NONE, null, sevenImages))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 이미지가_없어도_만들_수_있다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, null);

        assertThat(notice.getImages()).isEmpty();
    }

    @Test
    void 링크_종류가_있는데_주소가_없으면_거절한다() {
        assertThatThrownBy(() -> Notice.create("제목", "본문", AlarmLinkType.WEB, " ", List.of()))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 링크가_없음이면_주소를_저장하지_않는다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, "https://ignored", List.of());

        assertThat(notice.getLinkPath()).isNull();
    }

    @Test
    void 수정하면_이미지를_새_순서로_바꾸고_수정_시각을_갱신한다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_A, IMAGE_B));

        notice.update("새 제목", "새 본문", AlarmLinkType.WEB, "https://sopt.org", List.of(IMAGE_C, IMAGE_A));

        assertThat(notice.getImageUrls()).containsExactly(IMAGE_C, IMAGE_A);
        assertThat(notice.getUpdatedAt()).isNotNull();
        assertThat(notice.getTitle()).isEqualTo("새 제목");
        assertThat(notice.getLinkPath()).isEqualTo("https://sopt.org");
    }

    @Test
    void 삭제하면_삭제_시각을_남긴다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of());
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 0);

        notice.delete(now);

        assertThat(notice.isDeleted()).isTrue();
        assertThat(notice.getDeletedAt()).isEqualTo(now);
    }
}
