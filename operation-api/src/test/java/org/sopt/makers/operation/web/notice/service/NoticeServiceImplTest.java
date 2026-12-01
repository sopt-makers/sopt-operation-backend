package org.sopt.makers.operation.web.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.client.alarm.dto.InstantAlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;
import org.sopt.makers.operation.code.failure.NoticeFailureCode;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.notice.domain.Notice;
import org.sopt.makers.operation.notice.repository.NoticeRepository;
import org.sopt.makers.operation.web.alarm.service.AlarmTargetResolver;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class NoticeServiceImplTest {

    private static final long NOTICE_ID = 10L;
    private static final long ALARM_ID = 20L;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final AlarmContent PUSH = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Mock private NoticeRepository noticeRepository;
    @Mock private AlarmRepository alarmRepository;
    @Mock private AlarmTargetResolver alarmTargetResolver;
    @Mock private AlarmManager alarmManager;
    @Mock private NoticeImageStorage noticeImageStorage;
    @Mock private ValueConfig valueConfig;

    @InjectMocks
    private NoticeServiceImpl noticeService;

    @BeforeEach
    void setUp() {
        lenient().when(valueConfig.getGENERATION()).thenReturn(36);
        lenient().when(alarmTargetResolver.resolveTargetIds(any())).thenReturn(List.of("1", "2"));
        lenient().when(noticeRepository.save(any(Notice.class))).thenAnswer(invocation -> {
            Notice notice = invocation.getArgument(0);
            ReflectionTestUtils.setField(notice, "id", NOTICE_ID);
            return notice;
        });
        lenient().when(alarmRepository.save(any(Alarm.class))).thenAnswer(invocation -> {
            Alarm alarm = invocation.getArgument(0);
            ReflectionTestUtils.setField(alarm, "id", ALARM_ID);
            return alarm;
        });
    }

    @Test
    void 즉시_발송은_저장한_뒤_공지_ID를_실어_발송한다() {
        NoticeCreateRequest request = createRequest(AlarmType.INSTANT, null, null);

        long id = noticeService.createNotice(request).id();

        assertThat(id).isEqualTo(NOTICE_ID);
        InOrder order = inOrder(noticeRepository, alarmRepository, alarmManager);
        order.verify(noticeRepository).save(any(Notice.class));
        order.verify(alarmRepository).save(any(Alarm.class));
        ArgumentCaptor<InstantAlarmRequest> sent = ArgumentCaptor.forClass(InstantAlarmRequest.class);
        order.verify(alarmManager).sendInstant(sent.capture());
        assertThat(sent.getValue().noticeId()).isEqualTo(NOTICE_ID);
        assertThat(sent.getValue().category()).isEqualTo(AlarmCategory.OFFICIAL_NOTICE);
        assertThat(sent.getValue().targets()).containsExactly("1", "2");
    }

    @Test
    void 예약_발송은_공지_ID를_실어_예약한다() {
        LocalDateTime intendedAt = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        NoticeCreateRequest request = createRequest(
                AlarmType.RESERVED, intendedAt.format(DATE), intendedAt.format(TIME));

        noticeService.createNotice(request);

        ArgumentCaptor<ScheduleAlarmRequest> scheduled = ArgumentCaptor.forClass(ScheduleAlarmRequest.class);
        verify(alarmManager).sendSchedule(scheduled.capture());
        assertThat(scheduled.getValue().noticeId()).isEqualTo(NOTICE_ID);
        assertThat(scheduled.getValue().alarmId()).isEqualTo(ALARM_ID);
        assertThat(scheduled.getValue().scheduleDateTime()).isEqualTo(intendedAt);
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 예약_발송에_일시가_없으면_거절한다() {
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, null, null);

        assertThatThrownBy(() -> noticeService.createNotice(request)).isInstanceOf(NoticeException.class);
        verify(noticeRepository, never()).save(any());
    }

    @Test
    void 지난_일시로_예약하면_거절한다() {
        LocalDateTime past = LocalDateTime.now().minusMinutes(5);
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, past.format(DATE), past.format(TIME));

        assertThatThrownBy(() -> noticeService.createNotice(request)).isInstanceOf(NoticeException.class);
    }

    @Test
    void 발송_전_공지를_수정하면_푸시_문구와_일시를_바꾸고_다시_예약한다() {
        LocalDateTime previous = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        LocalDateTime next = previous.plusHours(2);
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, previous));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", next.format(DATE), next.format(TIME)));

        assertThat(notice.getTitle()).isEqualTo("새 제목");
        assertThat(alarm.getContent().getTitle()).isEqualTo("새 제목");
        assertThat(alarm.getIntendedAt()).isEqualTo(next);
        ArgumentCaptor<ScheduleAlarmRequest> rescheduled = ArgumentCaptor.forClass(ScheduleAlarmRequest.class);
        verify(alarmManager).reschedule(rescheduled.capture(), eq(previous));
        assertThat(rescheduled.getValue().scheduleDateTime()).isEqualTo(next);
        assertThat(rescheduled.getValue().noticeId()).isEqualTo(NOTICE_ID);
    }

    @Test
    void 발송_후_공지를_수정하면_본문만_바꾸고_푸시_문구는_그대로_둔다() {
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null));

        assertThat(notice.getTitle()).isEqualTo("새 제목");
        assertThat(alarm.getContent().getTitle()).isEqualTo("제목");
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 발송_후_공지의_일시를_바꾸려_하면_거절한다() {
        givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        LocalDateTime next = LocalDateTime.now().plusDays(1);

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", next.format(DATE), next.format(TIME))))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 예약_시각이_지났는데_콜백이_없는_공지는_발송된_것으로_보고_다시_예약하지_않는다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(3)));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null));

        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 발송_전_공지를_삭제하면_예약과_발송_정보를_지운다() {
        Notice notice = givenNotice();
        LocalDateTime intendedAt = LocalDateTime.now().plusDays(1);
        Alarm alarm = givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));

        noticeService.deleteNotice(NOTICE_ID);

        assertThat(notice.isDeleted()).isTrue();
        verify(alarmRepository).delete(alarm);
        verify(alarmManager).deleteSchedule(ALARM_ID, intendedAt);
    }

    @Test
    void 발송_후_공지를_삭제하면_발송_이력은_남긴다() {
        Notice notice = givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.deleteNotice(NOTICE_ID);

        assertThat(notice.isDeleted()).isTrue();
        verify(alarmRepository, never()).delete(any());
        verify(alarmManager, never()).deleteSchedule(anyLong(), any());
    }

    @Test
    void 발송_1분_전부터는_수정할_수_없다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusSeconds(30)));

        assertThatThrownBy(() -> noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null)))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_SENDING_SOON);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 발송_1분_전부터는_삭제할_수_없다() {
        Notice notice = givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusSeconds(30)));

        assertThatThrownBy(() -> noticeService.deleteNotice(NOTICE_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_SENDING_SOON);
        assertThat(notice.isDeleted()).isFalse();
    }

    @Test
    void 없는_날짜로_예약하면_보정하지_않고_거절한다() {
        String nextYear = String.valueOf(LocalDateTime.now().getYear() + 1);
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, nextYear + "-02-30", "10:00");

        assertThatThrownBy(() -> noticeService.createNotice(request))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_FORMAT);
    }

    @Test
    void 발송_후_수정_폼이_기존_일시를_그대로_보내도_본문은_수정된다() {
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH)); // intendedAt에 초가 있다
        LocalDateTime sameMinute = alarm.getIntendedAt();

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", sameMinute.format(DATE), sameMinute.format(TIME)));

        assertThat(notice.getTitle()).isEqualTo("새 제목");
    }

    @Test
    void 발송_전_수정에서_일시를_그대로_보내면_재예약_시각은_그대로다() {
        givenNotice();
        LocalDateTime intendedAt = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", intendedAt.format(DATE), intendedAt.format(TIME)));

        verify(alarmManager).reschedule(any(), eq(intendedAt));
    }

    @Test
    void 지금으로부터_1분_안쪽으로는_다시_예약할_수_없다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusDays(1)));
        LocalDateTime tooSoon = LocalDateTime.now().plusMinutes(1); // 분 단위로 잘려 now+1분보다 같거나 이르다

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", tooSoon.format(DATE), tooSoon.format(TIME))))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 지금으로부터_1분_안쪽으로는_예약할_수_없다() {
        LocalDateTime tooSoon = LocalDateTime.now().plusMinutes(1);
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, tooSoon.format(DATE), tooSoon.format(TIME));

        assertThatThrownBy(() -> noticeService.createNotice(request))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME);
    }

    @Test
    void CSV_대상이_비어_있으면_거절한다() {
        NoticeCreateRequest request = new NoticeCreateRequest(
                AlarmType.INSTANT, "제목", "본문", AlarmTargetType.CSV, null, null, List.of(),
                AlarmLinkType.NONE, null, List.of(), null, null);

        assertThatThrownBy(() -> noticeService.createNotice(request))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TARGET);
    }

    @Test
    void 전체_발송에_파트를_지정하면_거절한다() {
        NoticeCreateRequest request = new NoticeCreateRequest(
                AlarmType.INSTANT, "제목", "본문", AlarmTargetType.ALL, AlarmTargetPart.SERVER, null, null,
                AlarmLinkType.NONE, null, List.of(), null, null);

        assertThatThrownBy(() -> noticeService.createNotice(request))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TARGET);
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 푸시_본문은_100자로_자르고_공지_본문은_그대로_둔다() {
        String longContent = "가".repeat(150);
        NoticeCreateRequest request = new NoticeCreateRequest(
                AlarmType.INSTANT, "제목", longContent, AlarmTargetType.ALL, null, null, null,
                AlarmLinkType.NONE, null, List.of(), null, null);
        ArgumentCaptor<Notice> savedNotice = ArgumentCaptor.forClass(Notice.class);

        noticeService.createNotice(request);

        ArgumentCaptor<InstantAlarmRequest> sent = ArgumentCaptor.forClass(InstantAlarmRequest.class);
        verify(alarmManager).sendInstant(sent.capture());
        assertThat(sent.getValue().content()).hasSize(100).isEqualTo("가".repeat(97) + "...");
        verify(noticeRepository).save(savedNotice.capture());
        assertThat(savedNotice.getValue().getContent()).isEqualTo(longContent);
    }

    @Test
    void 푸시_본문을_자를_때_이모지를_반으로_자르지_않는다() {
        String content = "가".repeat(96) + "😀".repeat(10);

        String abbreviated = NoticeServiceImpl.abbreviateForPush(content);

        assertThat(abbreviated).isEqualTo("가".repeat(96) + "😀" + "...");
        assertThat(abbreviated.codePointCount(0, abbreviated.length())).isEqualTo(100);
    }

    @Test
    void 상태가_먼저_COMPLETED로_바뀐_예약_공지도_삭제하면_예약을_취소한다() {
        givenNotice();
        LocalDateTime intendedAt = LocalDateTime.now().plusDays(1);
        Alarm alarm = givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));
        alarm.updateStatusToComplete(LocalDateTime.now());

        noticeService.deleteNotice(NOTICE_ID);

        verify(alarmManager).deleteSchedule(ALARM_ID, intendedAt);
    }

    @Test
    void 없는_공지는_찾을_수_없다() {
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> noticeService.getNotice(NOTICE_ID)).isInstanceOf(NoticeException.class);
    }

    private Notice givenNotice() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of());
        ReflectionTestUtils.setField(notice, "id", NOTICE_ID);
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.of(notice));
        return notice;
    }

    private Alarm givenAlarm(Alarm alarm) {
        ReflectionTestUtils.setField(alarm, "id", ALARM_ID);
        alarm.linkNotice(NOTICE_ID);
        given(alarmRepository.findByNoticeId(NOTICE_ID)).willReturn(Optional.of(alarm));
        return alarm;
    }

    private static NoticeCreateRequest createRequest(AlarmType sendType, String postDate, String postTime) {
        return new NoticeCreateRequest(
                sendType, "제목", "본문", AlarmTargetType.ACTIVE, AlarmTargetPart.SERVER, null, null,
                AlarmLinkType.NONE, null, List.of(), postDate, postTime);
    }

    private static NoticeUpdateRequest updateRequest(String title, String postDate, String postTime) {
        return new NoticeUpdateRequest(title, "새 본문", AlarmLinkType.NONE, null, List.of(), postDate, postTime);
    }
}
