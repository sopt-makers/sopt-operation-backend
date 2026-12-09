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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.admin.domain.Admin;
import org.sopt.makers.operation.admin.repository.AdminRepository;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.alarm.repository.NoticeReminderSummary;
import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.client.alarm.dto.InstantAlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;
import org.sopt.makers.operation.code.failure.NoticeFailureCode;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.notice.domain.Notice;
import org.sopt.makers.operation.notice.repository.NoticeRepository;
import org.sopt.makers.operation.notice.repository.NoticeWithAlarm;
import org.sopt.makers.operation.web.alarm.service.AlarmTargetResolver;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.sopt.makers.operation.web.notice.dto.response.NoticeGetResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeListGetResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeTargetCountResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class NoticeServiceImplTest {

    private static final long NOTICE_ID = 10L;
    private static final long ALARM_ID = 20L;
    private static final long ADMIN_ID = 7L;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final AlarmContent PUSH = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Mock private NoticeRepository noticeRepository;
    @Mock private AlarmRepository alarmRepository;
    @Mock private AlarmTargetResolver alarmTargetResolver;
    @Mock private AlarmManager alarmManager;
    @Mock private NoticeImageStorage noticeImageStorage;
    @Mock private ValueConfig valueConfig;
    @Mock private AdminRepository adminRepository;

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

        long id = noticeService.createNotice(request, ADMIN_ID).id();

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
        LocalDateTime intendedAt = tomorrowAt(10, 0);
        NoticeCreateRequest request = createRequest(
                AlarmType.RESERVED, intendedAt.format(DATE), intendedAt.format(TIME));

        noticeService.createNotice(request, ADMIN_ID);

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

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID)).isInstanceOf(NoticeException.class);
        verify(noticeRepository, never()).save(any());
    }

    @Test
    void 지난_일시로_예약하면_거절한다() {
        LocalDateTime past = LocalDateTime.now().minusMinutes(5);
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, past.format(DATE), past.format(TIME));

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID)).isInstanceOf(NoticeException.class);
    }

    @Test
    void 발송_전_공지를_수정하면_푸시_문구와_일시를_바꾸고_다시_예약한다() {
        LocalDateTime previous = tomorrowAt(10, 0);
        LocalDateTime next = previous.plusHours(2);
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, previous));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", next.format(DATE), next.format(TIME)), ADMIN_ID);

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

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null), ADMIN_ID);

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
                NOTICE_ID, updateRequest("새 제목", next.format(DATE), next.format(TIME)), ADMIN_ID))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 예약_시각이_지났는데_콜백이_없는_공지는_발송된_것으로_보고_다시_예약하지_않는다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(3)));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null), ADMIN_ID);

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

        assertThatThrownBy(() -> noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null), ADMIN_ID))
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

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_FORMAT);
    }

    @Test
    void 발송_후_공지에_기존과_같은_일시를_보내도_거절한다() {
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        LocalDateTime sameMinute = alarm.getIntendedAt();

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", sameMinute.format(DATE), sameMinute.format(TIME)), ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_ALREADY_SENT);
        assertThat(notice.getTitle()).isEqualTo("제목");
    }

    @Test
    void 발송_후_공지에_일시_필드가_하나만_오거나_형식이_틀려도_이미_발송됨으로_거절한다() {
        givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        for (NoticeUpdateRequest request : List.of(
                updateRequest("새 제목", "2027-01-01", null),
                updateRequest("새 제목", null, "10:00"),
                updateRequest("새 제목", "2027/01/01", "25:00"))) {
            assertThatThrownBy(() -> noticeService.updateNotice(NOTICE_ID, request, ADMIN_ID))
                    .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_ALREADY_SENT);
        }
    }

    @Test
    void 수정_폼을_연_사이_예약_시각이_지나면_일시를_포함한_수정은_거절한다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(3)));
        LocalDateTime next = tomorrowAt(10, 0);

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", next.format(DATE), next.format(TIME)), ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_ALREADY_SENT);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 발송_전_수정에서_일시를_그대로_보내면_재예약_시각은_그대로다() {
        givenNotice();
        LocalDateTime intendedAt = tomorrowAt(10, 0);
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", intendedAt.format(DATE), intendedAt.format(TIME)), ADMIN_ID);

        verify(alarmManager).reschedule(any(), eq(intendedAt));
    }

    @Test
    void 지금으로부터_1분_안쪽으로는_다시_예약할_수_없다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusDays(1)));
        LocalDateTime tooSoon = LocalDateTime.now().plusMinutes(1); // 분 단위로 잘려 now+1분보다 같거나 이르다

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", tooSoon.format(DATE), tooSoon.format(TIME)), ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 지금으로부터_1분_안쪽으로는_예약할_수_없다() {
        LocalDateTime tooSoon = LocalDateTime.now().plusMinutes(1);
        NoticeCreateRequest request = createRequest(AlarmType.RESERVED, tooSoon.format(DATE), tooSoon.format(TIME));

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME);
    }

    @Test
    void CSV_대상이_비어_있으면_거절한다() {
        NoticeCreateRequest request = new NoticeCreateRequest(
                AlarmType.INSTANT, "제목", "본문", AlarmTargetType.CSV, null, null, List.of(),
                AlarmLinkType.NONE, null, List.of(), null, null);

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TARGET);
    }

    @Test
    void 전체_발송에_파트를_지정하면_거절한다() {
        NoticeCreateRequest request = new NoticeCreateRequest(
                AlarmType.INSTANT, "제목", "본문", AlarmTargetType.ALL, AlarmTargetPart.SERVER, null, null,
                AlarmLinkType.NONE, null, List.of(), null, null);

        assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID))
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

        noticeService.createNotice(request, ADMIN_ID);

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

    // ── 제목 20자 ─────────────────────────────────────────

    @Test
    void 제목이_21자면_작성을_거절한다() {
        assertThatThrownBy(() -> noticeService.createNotice(
                createRequest("가".repeat(21), AlarmType.INSTANT, null, null), ADMIN_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TITLE_LENGTH);
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 긴_제목의_기존_공지도_제목을_그대로_두면_본문을_수정할_수_있다() {
        Notice notice = givenNotice();
        String longTitle = "가".repeat(30);
        ReflectionTestUtils.setField(notice, "title", longTitle); // 20자 제한 전에 만든 공지
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.updateNotice(NOTICE_ID, updateRequest(longTitle, null, null), ADMIN_ID);

        assertThat(notice.getContent()).isEqualTo("새 본문");
    }

    // ── 예약 가능 시간 [08:00, 21:00) ─────────────────────

    @Test
    void 예약은_20시59분까지_08시부터_받는다() {
        for (LocalDateTime allowed : List.of(tomorrowAt(20, 59), tomorrowAt(8, 0))) {
            noticeService.createNotice(
                    createRequest(AlarmType.RESERVED, allowed.format(DATE), allowed.format(TIME)), ADMIN_ID);
        }

        verify(alarmManager, times(2)).sendSchedule(any());
    }

    @Test
    void 예약은_21시와_07시59분을_거절한다() {
        for (LocalDateTime rejected : List.of(tomorrowAt(21, 0), tomorrowAt(7, 59), tomorrowAt(0, 0))) {
            NoticeCreateRequest request =
                    createRequest(AlarmType.RESERVED, rejected.format(DATE), rejected.format(TIME));

            assertThatThrownBy(() -> noticeService.createNotice(request, ADMIN_ID))
                    .isInstanceOf(NoticeException.class)
                    .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME_WINDOW);
        }
        verify(noticeRepository, never()).save(any());
    }

    @Test
    void 일시를_예약_불가_시간으로_바꾸는_수정은_거절한다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, tomorrowAt(10, 0)));
        LocalDateTime night = tomorrowAt(21, 0);

        assertThatThrownBy(() -> noticeService.updateNotice(
                NOTICE_ID, updateRequest("새 제목", night.format(DATE), night.format(TIME)), ADMIN_ID))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME_WINDOW);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 예약_불가_시간의_기존_예약은_일시를_그대로_두면_수정할_수_있다() {
        givenNotice();
        LocalDateTime night = tomorrowAt(22, 0); // 제한 전에 잡은 예약
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, night));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", night.format(DATE), night.format(TIME)), ADMIN_ID);

        verify(alarmManager).reschedule(any(), eq(night));
    }

    @Test
    void 즉시_발송은_예약_가능_시간과_관계없다() {
        // 즉시 발송은 일시를 보지 않는다. 일시를 함께 보내도 무시한다.
        LocalDateTime night = tomorrowAt(23, 0);

        noticeService.createNotice(
                createRequest(AlarmType.INSTANT, night.format(DATE), night.format(TIME)), ADMIN_ID);

        verify(alarmManager).sendInstant(any());
    }

    // ── 작성자·수정자 ─────────────────────────────────────

    @Test
    void 작성하면_작성자와_수정자를_저장한다() {
        ArgumentCaptor<Notice> saved = ArgumentCaptor.forClass(Notice.class);

        noticeService.createNotice(createRequest(AlarmType.INSTANT, null, null), ADMIN_ID);

        verify(noticeRepository).save(saved.capture());
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(ADMIN_ID);
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo(ADMIN_ID);
    }

    @Test
    void 수정하면_수정자만_바꾼다() {
        Notice notice = givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.updateNotice(NOTICE_ID, updateRequest("새 제목", null, null), 99L);

        assertThat(notice.getCreatedBy()).isEqualTo(ADMIN_ID);
        assertThat(notice.getUpdatedBy()).isEqualTo(99L);
    }

    @Test
    void 상세는_작성자와_수정자의_이름을_주고_못_찾은_계정은_null이다() {
        Notice notice = givenNotice();
        ReflectionTestUtils.setField(notice, "updatedBy", 99L); // 지워진 계정
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        Admin admin = new Admin();
        admin.setId(ADMIN_ID);
        admin.setName("관리자");
        given(adminRepository.findById(ADMIN_ID)).willReturn(Optional.of(admin));
        given(adminRepository.findById(99L)).willReturn(Optional.empty());

        NoticeGetResponse response = noticeService.getNotice(NOTICE_ID);

        assertThat(response.createdBy().id()).isEqualTo(ADMIN_ID);
        assertThat(response.createdBy().name()).isEqualTo("관리자");
        assertThat(response.updatedBy()).isNull();
    }

    @Test
    void 작성자가_없는_기존_공지는_관리자를_조회하지_않는다() {
        Notice notice = givenNotice();
        ReflectionTestUtils.setField(notice, "createdBy", null);
        ReflectionTestUtils.setField(notice, "updatedBy", null);
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        NoticeGetResponse response = noticeService.getNotice(NOTICE_ID);

        assertThat(response.createdBy()).isNull();
        assertThat(response.updatedBy()).isNull();
        verify(adminRepository, never()).findById(any());
    }

    // ── 대상 인원 ─────────────────────────────────────────

    @Test
    void 상세의_대상_인원은_저장한_대상_수이고_전체_발송은_null이다() {
        givenNotice();
        AlarmTarget csv = AlarmTarget.partialForCsv(36, List.of("1", "2", "3"));
        givenAlarm(Alarm.instant(csv, PUSH));

        NoticeGetResponse response = noticeService.getNotice(NOTICE_ID);

        assertThat(response.targetCount()).isEqualTo(3);
        assertThat(response.readCount()).isNull();
    }

    @Test
    void 전체_발송의_대상_인원은_null이다() {
        givenNotice();
        AlarmTarget all = AlarmTarget.all(36);
        all.setTargetIds(List.of("1", "2"));
        givenAlarm(Alarm.instant(all, PUSH));

        assertThat(noticeService.getNotice(NOTICE_ID).targetCount()).isNull();
    }

    @Test
    void 발송_전_인원_조회는_활동_회원만_현재_기수와_파트로_센다() {
        given(alarmTargetResolver.resolveTargetIds(any())).willReturn(List.of("1", "2", "3"));

        NoticeTargetCountResponse response =
                noticeService.getTargetCount(AlarmTargetType.ACTIVE, AlarmTargetPart.SERVER);

        assertThat(response.targetCount()).isEqualTo(3);
        ArgumentCaptor<AlarmTarget> target = ArgumentCaptor.forClass(AlarmTarget.class);
        verify(alarmTargetResolver).resolveTargetIds(target.capture());
        assertThat(target.getValue().getTargetType()).isEqualTo(AlarmTargetType.ACTIVE);
        assertThat(target.getValue().getTargetPart()).isEqualTo(AlarmTargetPart.SERVER);
        assertThat(target.getValue().getGeneration()).isEqualTo(36);
    }

    @Test
    void 발송_전_인원_조회에서_파트를_비우면_전체_파트다() {
        noticeService.getTargetCount(AlarmTargetType.ACTIVE, null);

        ArgumentCaptor<AlarmTarget> target = ArgumentCaptor.forClass(AlarmTarget.class);
        verify(alarmTargetResolver).resolveTargetIds(target.capture());
        assertThat(target.getValue().getTargetPart()).isEqualTo(AlarmTargetPart.ALL);
    }

    @Test
    void 발송_전_인원_조회에서_전체_발송은_null이고_CSV는_거절한다() {
        assertThat(noticeService.getTargetCount(AlarmTargetType.ALL, null).targetCount()).isNull();
        assertThatThrownBy(() -> noticeService.getTargetCount(AlarmTargetType.CSV, null))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.INVALID_NOTICE_TARGET_COUNT_TYPE);
        verify(alarmTargetResolver, never()).resolveTargetIds(any());
    }

    // ── 발송 뒤 수정 여부 ─────────────────────────────────

    @Test
    void 발송_뒤에_고친_공지는_수정됨으로_본다() {
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        ReflectionTestUtils.setField(notice, "updatedAt", alarm.getIntendedAt().plusMinutes(1));

        assertThat(noticeService.getNotice(NOTICE_ID).editedAfterSend()).isTrue();
    }

    @Test
    void 발송_전에_고친_공지는_수정됨으로_보지_않는다() {
        Notice notice = givenNotice();
        Alarm alarm = givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        ReflectionTestUtils.setField(notice, "updatedAt", alarm.getIntendedAt().minusMinutes(1));

        assertThat(noticeService.getNotice(NOTICE_ID).editedAfterSend()).isFalse();
    }

    @Test
    void 발송_전_예약_공지는_수정해도_수정됨이_아니다() {
        Notice notice = givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, tomorrowAt(10, 0)));
        ReflectionTestUtils.setField(notice, "updatedAt", LocalDateTime.now());

        assertThat(noticeService.getNotice(NOTICE_ID).editedAfterSend()).isFalse();
    }

    // ── 리마인드 ──────────────────────────────────────────

    @Test
    void 리마인드는_첫_발송과_같은_대상에게_제목에_접두어를_붙여_보낸다() {
        Notice notice = givenNotice();
        AlarmTarget target = AlarmTarget.partialForActive(36, AlarmTargetPart.SERVER, List.of("1", "2"));
        Alarm firstSend = givenAlarm(Alarm.instant(target, PUSH));
        notice.update("바뀐 제목", "가".repeat(150), AlarmLinkType.WEB, "https://sopt.org", List.of(), ADMIN_ID);

        noticeService.sendReminder(NOTICE_ID);

        ArgumentCaptor<Alarm> saved = ArgumentCaptor.forClass(Alarm.class);
        InOrder order = inOrder(alarmRepository, alarmManager);
        order.verify(alarmRepository).save(saved.capture());
        order.verify(alarmRepository).flush();
        ArgumentCaptor<InstantAlarmRequest> sent = ArgumentCaptor.forClass(InstantAlarmRequest.class);
        order.verify(alarmManager).sendInstant(sent.capture());

        Alarm reminder = saved.getValue();
        assertThat(reminder).isNotSameAs(firstSend);
        assertThat(reminder.isReminder()).isTrue();
        assertThat(reminder.getNoticeId()).isEqualTo(NOTICE_ID);
        assertThat(reminder.getType()).isEqualTo(AlarmType.INSTANT);
        assertThat(reminder.getSendAt()).isNotNull();
        assertThat(reminder.getTarget()).isNotSameAs(firstSend.getTarget());
        assertThat(sent.getValue().title()).isEqualTo("[리마인드] 바뀐 제목");
        assertThat(sent.getValue().content()).isEqualTo("가".repeat(97) + "...");
        assertThat(sent.getValue().link()).isEqualTo("https://sopt.org");
        assertThat(sent.getValue().category()).isEqualTo(AlarmCategory.OFFICIAL_NOTICE);
        assertThat(sent.getValue().noticeId()).isEqualTo(NOTICE_ID);
        assertThat(sent.getValue().targetType()).isEqualTo(AlarmTargetType.ACTIVE);
        assertThat(sent.getValue().targets()).containsExactly("1", "2");
        verify(alarmTargetResolver, never()).resolveTargetIds(any()); // 대상을 다시 계산하지 않는다
        assertThat(firstSend.isReminder()).isFalse();
    }

    @Test
    void 전체_발송_공지의_리마인드도_전체_발송이다() {
        givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.sendReminder(NOTICE_ID);

        ArgumentCaptor<InstantAlarmRequest> sent = ArgumentCaptor.forClass(InstantAlarmRequest.class);
        verify(alarmManager).sendInstant(sent.capture());
        assertThat(sent.getValue().targetType()).isEqualTo(AlarmTargetType.ALL);
    }

    @Test
    void 리마인드는_공지_내용과_수정_시각을_바꾸지_않는다() {
        Notice notice = givenNotice();
        LocalDateTime updatedAt = LocalDateTime.now().minusDays(1);
        ReflectionTestUtils.setField(notice, "updatedAt", updatedAt);
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.sendReminder(NOTICE_ID);

        assertThat(notice.getTitle()).isEqualTo("제목");
        assertThat(notice.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(notice.getUpdatedBy()).isEqualTo(ADMIN_ID);
    }

    @Test
    void 발송_전_공지는_리마인드할_수_없다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, tomorrowAt(10, 0)));

        assertThatThrownBy(() -> noticeService.sendReminder(NOTICE_ID))
                .isInstanceOf(NoticeException.class)
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_NOT_SENT);
        verify(alarmRepository, never()).save(any());
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 발송_실패한_공지는_리마인드할_수_없다() {
        givenNotice();
        Alarm alarm = givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(5)));
        alarm.updateStatusToFailed();

        assertThatThrownBy(() -> noticeService.sendReminder(NOTICE_ID))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOTICE_NOT_SENT);
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 상태_콜백이_없어도_예약_시각이_지난_공지는_리마인드할_수_있다() {
        givenNotice();
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(5)));

        noticeService.sendReminder(NOTICE_ID);

        verify(alarmManager).sendInstant(any());
    }

    @Test
    void 삭제된_공지는_리마인드할_수_없다() {
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> noticeService.sendReminder(NOTICE_ID))
                .extracting("failureCode").isEqualTo(NoticeFailureCode.NOT_FOUND_NOTICE);
    }

    @Test
    void 상세와_목록은_리마인드_횟수와_마지막_시각을_준다() {
        givenNotice();
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));
        LocalDateTime last = LocalDateTime.now().minusHours(1);
        given(alarmRepository.findReminderSummaries(List.of(NOTICE_ID)))
                .willReturn(Map.of(NOTICE_ID, new NoticeReminderSummary(2, last)));

        NoticeGetResponse response = noticeService.getNotice(NOTICE_ID);

        assertThat(response.reminderCount()).isEqualTo(2);
        assertThat(response.lastRemindedAt()).isEqualTo(last);
    }

    @Test
    void 목록은_본문과_리마인드_집계를_준다() {
        Notice notice = Notice.create("제목", "목록 본문", AlarmLinkType.NONE, null, List.of(), ADMIN_ID);
        ReflectionTestUtils.setField(notice, "id", NOTICE_ID);
        Alarm alarm = Alarm.instant(AlarmTarget.partialForCsv(36, List.of("1")), PUSH);
        Notice other = Notice.create("다른 공지", "본문", AlarmLinkType.NONE, null, List.of(), ADMIN_ID);
        ReflectionTestUtils.setField(other, "id", NOTICE_ID + 1);
        given(noticeRepository.findOrderByCreatedAt(any(), any(), any(), any())).willReturn(List.of(
                new NoticeWithAlarm(notice, alarm), new NoticeWithAlarm(other, alarm)));
        given(alarmRepository.findReminderSummaries(List.of(NOTICE_ID, NOTICE_ID + 1)))
                .willReturn(Map.of(NOTICE_ID, new NoticeReminderSummary(1, LocalDateTime.now())));

        NoticeListGetResponse response = noticeService.getNotices(null, null, PageRequest.of(0, 10));

        assertThat(response.notices().get(0).content()).isEqualTo("목록 본문");
        assertThat(response.notices().get(0).reminderCount()).isEqualTo(1);
        assertThat(response.notices().get(0).targetCount()).isEqualTo(1);
        assertThat(response.notices().get(0).readCount()).isNull();
        assertThat(response.notices().get(1).reminderCount()).isZero();
        assertThat(response.notices().get(1).lastRemindedAt()).isNull();
    }

    @Test
    void 리마인드_제목이_255자를_넘으면_자른다() {
        String longTitle = "가".repeat(250); // 20자 제한 전에 만든 공지

        String title = NoticeServiceImpl.reminderTitle(longTitle);

        assertThat(title).startsWith("[리마인드] ").hasSize(255);
        assertThat(NoticeServiceImpl.reminderTitle("공지")).isEqualTo("[리마인드] 공지");
    }

    // ── 바뀐 것이 없는 저장 ───────────────────────────────

    @Test
    void 발송_후_공지를_그대로_저장하면_수정_시각과_수정자를_바꾸지_않는다() {
        Notice notice = givenNotice();
        LocalDateTime updatedAt = LocalDateTime.now().minusDays(1);
        ReflectionTestUtils.setField(notice, "updatedAt", updatedAt);
        givenAlarm(Alarm.instant(AlarmTarget.all(36), PUSH));

        noticeService.updateNotice(NOTICE_ID, sameContentRequest(null, null), 99L);

        assertThat(notice.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(notice.getUpdatedBy()).isEqualTo(ADMIN_ID);
    }

    @Test
    void 발송_전_공지를_내용과_일시_그대로_저장하면_다시_예약하지_않는다() {
        Notice notice = givenNotice();
        LocalDateTime updatedAt = LocalDateTime.now().minusDays(1);
        ReflectionTestUtils.setField(notice, "updatedAt", updatedAt);
        LocalDateTime intendedAt = tomorrowAt(10, 0);
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));

        noticeService.updateNotice(
                NOTICE_ID, sameContentRequest(intendedAt.format(DATE), intendedAt.format(TIME)), 99L);

        assertThat(notice.getUpdatedAt()).isEqualTo(updatedAt);
        verify(alarmManager, never()).reschedule(any(), any());
    }

    @Test
    void 발송_전_공지의_일시만_바꿔도_다시_예약하고_수정자를_남긴다() {
        Notice notice = givenNotice();
        LocalDateTime previous = tomorrowAt(10, 0);
        LocalDateTime next = tomorrowAt(11, 0);
        givenAlarm(Alarm.scheduled(AlarmTarget.all(36), PUSH, previous));

        noticeService.updateNotice(NOTICE_ID, sameContentRequest(next.format(DATE), next.format(TIME)), 99L);

        verify(alarmManager).reschedule(any(), eq(previous));
        assertThat(notice.getUpdatedBy()).isEqualTo(99L);
    }

    private static NoticeUpdateRequest sameContentRequest(String postDate, String postTime) {
        return new NoticeUpdateRequest("제목", "본문", AlarmLinkType.NONE, null, List.of(), postDate, postTime);
    }

    private static LocalDateTime tomorrowAt(int hour, int minute) {
        return LocalDate.now().plusDays(1).atTime(LocalTime.of(hour, minute));
    }

    private Notice givenNotice() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of(), ADMIN_ID);
        ReflectionTestUtils.setField(notice, "id", NOTICE_ID);
        given(noticeRepository.findByIdAndDeletedAtIsNull(NOTICE_ID)).willReturn(Optional.of(notice));
        return notice;
    }

    private Alarm givenAlarm(Alarm alarm) {
        ReflectionTestUtils.setField(alarm, "id", ALARM_ID);
        alarm.linkNotice(NOTICE_ID);
        given(alarmRepository.findByNoticeIdAndIsReminderFalse(NOTICE_ID)).willReturn(Optional.of(alarm));
        return alarm;
    }

    private static NoticeCreateRequest createRequest(AlarmType sendType, String postDate, String postTime) {
        return createRequest("제목", sendType, postDate, postTime);
    }

    private static NoticeCreateRequest createRequest(
            String title, AlarmType sendType, String postDate, String postTime
    ) {
        return new NoticeCreateRequest(
                sendType, title, "본문", AlarmTargetType.ACTIVE, AlarmTargetPart.SERVER, null, null,
                AlarmLinkType.NONE, null, List.of(), postDate, postTime);
    }

    private static NoticeUpdateRequest updateRequest(String title, String postDate, String postTime) {
        return new NoticeUpdateRequest(title, "새 본문", AlarmLinkType.NONE, null, List.of(), postDate, postTime);
    }
}
