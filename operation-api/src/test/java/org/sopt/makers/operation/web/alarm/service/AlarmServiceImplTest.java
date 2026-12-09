package org.sopt.makers.operation.web.alarm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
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
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.code.failure.AlarmFailureCode;
import org.sopt.makers.operation.exception.AlarmException;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmInstantSendRequest;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmScheduleSendRequest;

@ExtendWith(MockitoExtension.class)
class AlarmServiceImplTest {

    private static final AlarmContent PUSH = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Mock private AlarmRepository alarmRepository;
    @Mock private AlarmTargetResolver alarmTargetResolver;
    @Mock private AlarmManager alarmManager;

    @InjectMocks
    private AlarmServiceImpl alarmService;

    @Test
    void 일반_알림으로_공식_공지_카테고리를_즉시_발송하면_거절한다() {
        AlarmInstantSendRequest request = new AlarmInstantSendRequest(
                "제목", "본문", AlarmCategory.OFFICIAL_NOTICE, AlarmTargetType.CSV, null, 36,
                List.of("1"), AlarmLinkType.NONE, null);

        assertThatThrownBy(() -> alarmService.sendInstantAlarm(request))
                .isInstanceOf(AlarmException.class)
                .extracting("failureCode").isEqualTo(AlarmFailureCode.INVALID_OFFICIAL_NOTICE_CATEGORY);
        verify(alarmManager, never()).sendInstant(any());
    }

    @Test
    void 일반_알림으로_공식_공지_카테고리를_예약하면_거절한다() {
        AlarmScheduleSendRequest request = new AlarmScheduleSendRequest(
                "제목", "본문", AlarmCategory.OFFICIAL_NOTICE, AlarmTargetType.CSV, List.of("1"), null, 36,
                AlarmLinkType.NONE, null, LocalDate.now().plusDays(1).toString(), "10:00");

        assertThatThrownBy(() -> alarmService.sendScheduleAlarm(request))
                .isInstanceOf(AlarmException.class)
                .extracting("failureCode").isEqualTo(AlarmFailureCode.INVALID_OFFICIAL_NOTICE_CATEGORY);
        verify(alarmRepository, never()).save(any());
    }

    @Test
    void 실패_콜백을_받으면_알림을_FAILED로_바꾼다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(1));
        given(alarmRepository.findById(1L)).willReturn(Optional.of(alarm));

        alarmService.updateAlarmStatusToFailed(1L);

        assertThat(alarm.getStatus()).isEqualTo(AlarmStatus.FAILED);
    }

    @Test
    void 이미_FAILED인_알림에_실패_콜백이_다시_와도_성공한다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().minusMinutes(1));
        alarm.updateStatusToFailed();
        given(alarmRepository.findById(1L)).willReturn(Optional.of(alarm));

        alarmService.updateAlarmStatusToFailed(1L);

        assertThat(alarm.getStatus()).isEqualTo(AlarmStatus.FAILED);
    }

    @Test
    void 없는_알림의_실패_콜백은_404다() {
        given(alarmRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> alarmService.updateAlarmStatusToFailed(1L))
                .isInstanceOf(AlarmException.class)
                .extracting("failureCode").isEqualTo(AlarmFailureCode.NOT_FOUND_ALARM);
    }
}
