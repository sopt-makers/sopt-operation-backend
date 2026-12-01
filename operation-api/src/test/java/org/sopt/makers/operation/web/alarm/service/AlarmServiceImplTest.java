package org.sopt.makers.operation.web.alarm.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.code.failure.AlarmFailureCode;
import org.sopt.makers.operation.exception.AlarmException;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmInstantSendRequest;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmScheduleSendRequest;

@ExtendWith(MockitoExtension.class)
class AlarmServiceImplTest {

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
}
