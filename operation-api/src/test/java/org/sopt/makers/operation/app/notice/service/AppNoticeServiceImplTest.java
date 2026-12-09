package org.sopt.makers.operation.app.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.notice.domain.Notice;
import org.sopt.makers.operation.notice.repository.NoticeRepository;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AppNoticeServiceImplTest {

    private static final long NOTICE_ID = 10L;
    private static final long RECEIVER = 1L;
    private static final long STRANGER = 99L;
    private static final AlarmContent PUSH = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Mock private NoticeRepository noticeRepository;
    @Mock private AlarmRepository alarmRepository;

    @InjectMocks
    private AppNoticeServiceImpl appNoticeService;

    @Test
    void 받은_사람은_공지_본문과_이미지를_본다() {
        givenNotice(List.of("https://b/notice-images/a.png"));
        givenAlarm(Alarm.instant(AlarmTarget.partialForActive(36, AlarmTargetPart.SERVER, List.of("1")), PUSH));

        var response = appNoticeService.getNotice(RECEIVER, NOTICE_ID);

        assertThat(response.id()).isEqualTo(NOTICE_ID);
        assertThat(response.images()).extracting(image -> image.url())
                .containsExactly("https://b/notice-images/a.png");
    }

    @Test
    void 대상이_아니면_404다() {
        givenNotice(List.of());
        givenAlarm(Alarm.instant(AlarmTarget.partialForCsv(36, List.of("1")), PUSH));

        assertThatThrownBy(() -> appNoticeService.getNotice(STRANGER, NOTICE_ID))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 전체_발송은_targets에_없어도_본다() {
        givenNotice(List.of());
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        assertThat(appNoticeService.getNotice(STRANGER, NOTICE_ID).id()).isEqualTo(NOTICE_ID);
    }

    @Test
    void 발송_전_예약_공지는_404다() {
        givenNotice(List.of());
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> appNoticeService.getNotice(RECEIVER, NOTICE_ID))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 예약_시각이_지났으면_상태_콜백이_없어도_본다() {
        givenNotice(List.of());
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(1)));

        assertThat(appNoticeService.getNotice(RECEIVER, NOTICE_ID).id()).isEqualTo(NOTICE_ID);
    }

    @Test
    void 상태가_먼저_COMPLETED로_바뀌어도_발송_전_예약_공지는_404다() {
        givenNotice(List.of());
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusHours(1));
        alarm.updateStatusToComplete(LocalDateTime.now());
        givenAlarm(alarm);

        assertThatThrownBy(() -> appNoticeService.getNotice(RECEIVER, NOTICE_ID))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 삭제된_공지는_404다() {
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> appNoticeService.getNotice(RECEIVER, NOTICE_ID))
                .isInstanceOf(NoticeException.class);
    }

    private void givenNotice(List<String> imageUrls) {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, imageUrls, null);
        ReflectionTestUtils.setField(notice, "id", NOTICE_ID);
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.of(notice));
    }

    private void givenAlarm(Alarm alarm) {
        alarm.linkNotice(NOTICE_ID);
        given(alarmRepository.findByNoticeIdAndIsReminderFalse(NOTICE_ID)).willReturn(Optional.of(alarm));
    }
}
