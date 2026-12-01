package org.sopt.makers.operation.client.alarm;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.exception.AlarmException;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class ScheduleAlarmDeleterTest {

    @Mock private SchedulerClient schedulerClient;

    @InjectMocks
    private ScheduleAlarmDeleter scheduleAlarmDeleter;

    @Test
    void 지울_스케줄이_이미_없으면_성공으로_본다() {
        willThrow(ResourceNotFoundException.builder().message("gone").build())
                .given(schedulerClient).deleteSchedule(any(DeleteScheduleRequest.class));

        assertThatCode(() -> scheduleAlarmDeleter.deleteAlarm(20L, LocalDateTime.of(2030, 1, 1, 10, 0)))
                .doesNotThrowAnyException();
    }

    @Test
    void 그_밖의_실패는_예외로_알린다() {
        willThrow(new RuntimeException("scheduler down"))
                .given(schedulerClient).deleteSchedule(any(DeleteScheduleRequest.class));

        assertThatThrownBy(() -> scheduleAlarmDeleter.deleteAlarm(20L, LocalDateTime.of(2030, 1, 1, 10, 0)))
                .isInstanceOf(AlarmException.class);
    }
}
