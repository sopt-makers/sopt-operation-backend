package org.sopt.makers.operation.client.alarm;

import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_REQUEST_DATE_FORMAT;
import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_REQUEST_SCHEDULE_TIME_FORMAT;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.sopt.makers.operation.code.failure.AlarmFailureCode;
import org.sopt.makers.operation.exception.AlarmException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.val;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;

@Component
@RequiredArgsConstructor
public class ScheduleAlarmDeleter {

    private final SchedulerClient schedulerClient;

    public void deleteAlarm(long alarmId, LocalDateTime scheduleDateTime) {
        try {
            val eventName = generateEventName(alarmId, scheduleDateTime);
            schedulerClient.deleteSchedule(DeleteScheduleRequest.builder()
                    .name(eventName)
                    .build());
        } catch (ResourceNotFoundException e) {
            // 지우려던 스케줄이 이미 없다(실행 뒤 자동 삭제, 수동 정리 등). 결과는 같으므로 성공으로 본다.
            // 실패로 보면 그 알림·공지는 발송 시각까지 삭제할 수 없게 된다.
        } catch (RuntimeException e) {
            throw new AlarmException(AlarmFailureCode.FAIL_DELETE_SCHEDULE_ALARM);
        }
    }

    private String generateEventName(long alarmId, LocalDateTime scheduleDateTime) {
        val dateData = scheduleDateTime.toLocalDate().format(DateTimeFormatter.ofPattern(ALARM_REQUEST_DATE_FORMAT));
        val timeData = scheduleDateTime.toLocalTime().format(DateTimeFormatter.ofPattern(ALARM_REQUEST_SCHEDULE_TIME_FORMAT));
        return String.format("%s_%s_%d", dateData, timeData, alarmId);
    }
}
