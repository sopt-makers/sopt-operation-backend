package org.sopt.makers.operation.notice.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.code.failure.NoticeFailureCode;
import org.sopt.makers.operation.exception.NoticeException;
import org.springframework.test.util.ReflectionTestUtils;

class NoticeTest {

    private static final String IMAGE_A = "https://bucket/notice-images/a.png";
    private static final String IMAGE_B = "https://bucket/notice-images/b.png";
    private static final String IMAGE_C = "https://bucket/notice-images/c.png";

    @Test
    void 이미지는_보낸_순서를_유지한다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_B, IMAGE_A), null);

        assertThat(notice.getImageUrls()).containsExactly(IMAGE_B, IMAGE_A);
    }

    @Test
    void 이미지는_6장까지만_첨부할_수_있다() {
        List<String> sevenImages = List.of("1", "2", "3", "4", "5", "6", "7");

        assertThatThrownBy(() -> Notice.create("제목", "본문", AlarmLinkType.NONE, null, sevenImages, null))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 이미지가_없어도_만들_수_있다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, null, null);

        assertThat(notice.getImages()).isEmpty();
    }

    @Test
    void 링크_종류가_있는데_주소가_없으면_거절한다() {
        assertThatThrownBy(() -> Notice.create("제목", "본문", AlarmLinkType.WEB, " ", List.of(), null))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 링크가_없음이면_주소를_저장하지_않는다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, "https://ignored", List.of(), null);

        assertThat(notice.getLinkPath()).isNull();
    }

    @Test
    void 수정하면_이미지를_새_순서로_바꾸고_수정_시각을_갱신한다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_A, IMAGE_B), null);

        notice.update("새 제목", "새 본문", AlarmLinkType.WEB, "https://sopt.org", List.of(IMAGE_C, IMAGE_A), null);

        assertThat(notice.getImageUrls()).containsExactly(IMAGE_C, IMAGE_A);
        assertThat(notice.getUpdatedAt()).isNotNull();
        assertThat(notice.getTitle()).isEqualTo("새 제목");
        assertThat(notice.getLinkPath()).isEqualTo("https://sopt.org");
    }

    @Test
    void 삭제하면_삭제_시각을_남긴다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(), null);
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 0);

        notice.delete(now);

        assertThat(notice.isDeleted()).isTrue();
        assertThat(notice.getDeletedAt()).isEqualTo(now);
    }

    @Test
    void 제목은_코드포인트로_20자까지_받는다() {
        assertThat(Notice.create("가".repeat(20), "본문", AlarmLinkType.NONE, null, List.of(), 1L).getTitle())
                .hasSize(20);
        assertThat(Notice.create("😀".repeat(20), "본문", AlarmLinkType.NONE, null, List.of(), 1L).getTitle())
                .hasSize(40);
        assertThatThrownBy(() -> Notice.create("가".repeat(21), "본문", AlarmLinkType.NONE, null, List.of(), 1L))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TITLE_LENGTH);
        assertThatThrownBy(() -> Notice.create("😀".repeat(21), "본문", AlarmLinkType.NONE, null, List.of(), 1L))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TITLE_LENGTH);
    }

    @Test
    void 수정은_제목이_바뀐_경우에만_길이를_본다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(), 1L);
        String legacyTitle = "가".repeat(30);
        ReflectionTestUtils.setField(notice, "title", legacyTitle);

        notice.update(legacyTitle, "새 본문", AlarmLinkType.NONE, null, List.of(), 2L);

        assertThat(notice.getContent()).isEqualTo("새 본문");
        assertThatThrownBy(() -> notice.update("나".repeat(21), "새 본문", AlarmLinkType.NONE, null, List.of(), 2L))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TITLE_LENGTH);
    }

    @Test
    void 작성자는_작성_때만_정하고_수정자는_수정할_때마다_바뀐다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(), 1L);
        assertThat(notice.getCreatedBy()).isEqualTo(1L);
        assertThat(notice.getUpdatedBy()).isEqualTo(1L);

        notice.update("제목", "새 본문", AlarmLinkType.NONE, null, List.of(), 2L);

        assertThat(notice.getCreatedBy()).isEqualTo(1L);
        assertThat(notice.getUpdatedBy()).isEqualTo(2L);
    }

    @Test
    void 저장할_때와_같은_기준으로_내용이_같은지_본다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_A), 1L);

        assertThat(notice.hasSameContent("제목", "본문", AlarmLinkType.NONE, "https://ignored", List.of(IMAGE_A))).isTrue();
        assertThat(notice.hasSameContent("제목", "본문", AlarmLinkType.NONE, null, List.of(IMAGE_B, IMAGE_A))).isFalse();
        assertThat(notice.hasSameContent("제목", "본문 ", AlarmLinkType.NONE, null, List.of(IMAGE_A))).isFalse();
        assertThat(notice.hasSameContent("제목", "본문", AlarmLinkType.WEB, "https://sopt.org", List.of(IMAGE_A))).isFalse();

        Notice noImages = Notice.create("제목", "본문", AlarmLinkType.NONE, null, null, 1L);
        assertThat(noImages.hasSameContent("제목", "본문", AlarmLinkType.NONE, null, null)).isTrue();
        assertThat(noImages.hasSameContent("제목", "본문", AlarmLinkType.NONE, null, List.of())).isTrue();
    }
}
