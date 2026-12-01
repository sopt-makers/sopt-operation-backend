package org.sopt.makers.operation.client.alarm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.AlarmException;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.CreateScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;
import software.amazon.awssdk.services.scheduler.model.UpdateScheduleRequest;

/** 공지 수정이 쓰는 재예약. 스케줄 이름이 "날짜_시각_alarmId"라 시각이 바뀌면 다른 스케줄이 된다. */
@ExtendWith(MockitoExtension.class)
class ScheduleAlarmSenderTest {

    private static final long ALARM_ID = 20L;
    private static final LocalDateTime PREVIOUS = LocalDateTime.of(2030, 1, 1, 10, 0);
    private static final String PREVIOUS_NAME = "2030-01-01_10-00_20";
    private static final LocalDateTime NEXT = LocalDateTime.of(2030, 1, 1, 12, 30);
    private static final String NEXT_NAME = "2030-01-01_12-30_20";

    @Mock private ValueConfig valueConfig;
    @Mock private SchedulerClient schedulerClient;

    private ScheduleAlarmSender scheduleAlarmSender;

    @BeforeEach
    void setUp() {
        scheduleAlarmSender = new ScheduleAlarmSender(valueConfig, schedulerClient, new ObjectMapper());
    }

    @Test
    void 시각이_같으면_같은_스케줄을_덮어쓴다() {
        scheduleAlarmSender.reschedule(requestAt(PREVIOUS), PREVIOUS);

        ArgumentCaptor<UpdateScheduleRequest> updated = ArgumentCaptor.forClass(UpdateScheduleRequest.class);
        verify(schedulerClient).updateSchedule(updated.capture());
        assertThat(updated.getValue().name()).isEqualTo(PREVIOUS_NAME);
        assertThat(updated.getValue().target().input()).contains("\"noticeId\":7");
        verify(schedulerClient, never()).createSchedule(any(CreateScheduleRequest.class));
        verify(schedulerClient, never()).deleteSchedule(any(DeleteScheduleRequest.class));
    }

    @Test
    void 시각이_바뀌면_새_스케줄을_만든_뒤_옛_스케줄을_지운다() {
        scheduleAlarmSender.reschedule(requestAt(NEXT), PREVIOUS);

        InOrder order = inOrder(schedulerClient);
        order.verify(schedulerClient).createSchedule(argThat((CreateScheduleRequest r) -> r.name().equals(NEXT_NAME)));
        order.verify(schedulerClient).deleteSchedule(argThat((DeleteScheduleRequest r) -> r.name().equals(PREVIOUS_NAME)));
        verify(schedulerClient, never()).updateSchedule(any(UpdateScheduleRequest.class));
    }

    @Test
    void 옛_스케줄_삭제가_실패하면_새_스케줄을_되돌려_두_번_발송되지_않게_한다() {
        willThrow(new RuntimeException("scheduler down"))
                .given(schedulerClient)
                .deleteSchedule(argThat((DeleteScheduleRequest r) -> r != null && r.name().equals(PREVIOUS_NAME)));

        assertThatThrownBy(() -> scheduleAlarmSender.reschedule(requestAt(NEXT), PREVIOUS))
                .isInstanceOf(AlarmException.class);

        verify(schedulerClient).deleteSchedule(argThat((DeleteScheduleRequest r) -> r.name().equals(NEXT_NAME)));
    }

    @Test
    void 새_스케줄_생성이_실패하면_옛_스케줄은_건드리지_않는다() {
        willThrow(new RuntimeException("scheduler down"))
                .given(schedulerClient).createSchedule(any(CreateScheduleRequest.class));

        assertThatThrownBy(() -> scheduleAlarmSender.reschedule(requestAt(NEXT), PREVIOUS))
                .isInstanceOf(AlarmException.class);

        verify(schedulerClient, never()).deleteSchedule(any(DeleteScheduleRequest.class));
    }

    @Test
    void 덮어쓸_스케줄이_없으면_새로_만든다() {
        willThrow(ResourceNotFoundException.builder().message("gone").build())
                .given(schedulerClient).updateSchedule(any(UpdateScheduleRequest.class));

        scheduleAlarmSender.reschedule(requestAt(PREVIOUS), PREVIOUS);

        verify(schedulerClient).createSchedule(argThat((CreateScheduleRequest r) -> r.name().equals(PREVIOUS_NAME)));
    }

    @Test
    void 옛_스케줄이_이미_없으면_새_스케줄을_남기고_성공한다() {
        willThrow(ResourceNotFoundException.builder().message("gone").build())
                .given(schedulerClient).deleteSchedule(any(DeleteScheduleRequest.class));

        scheduleAlarmSender.reschedule(requestAt(NEXT), PREVIOUS);

        verify(schedulerClient).createSchedule(argThat((CreateScheduleRequest r) -> r.name().equals(NEXT_NAME)));
        verify(schedulerClient, never()).deleteSchedule(argThat((DeleteScheduleRequest r) -> r.name().equals(NEXT_NAME)));
    }

    @Test
    void 전체_발송_예약에는_사용자_ID_목록을_싣지_않는다() {
        scheduleAlarmSender.reschedule(requestAt(PREVIOUS), PREVIOUS);

        ArgumentCaptor<UpdateScheduleRequest> updated = ArgumentCaptor.forClass(UpdateScheduleRequest.class);
        verify(schedulerClient).updateSchedule(updated.capture());
        assertThat(updated.getValue().target().input()).contains("\"userIds\":null");
    }

    private static ScheduleAlarmRequest requestAt(LocalDateTime intendedAt) {
        Alarm alarm = Alarm.scheduled(
                AlarmTarget.all(36),
                AlarmContent.withoutLink("제목", "본문", AlarmCategory.OFFICIAL_NOTICE),
                intendedAt);
        ReflectionTestUtils.setField(alarm, "id", ALARM_ID);
        alarm.linkNotice(7L);
        return ScheduleAlarmRequest.of(alarm);
    }
}
