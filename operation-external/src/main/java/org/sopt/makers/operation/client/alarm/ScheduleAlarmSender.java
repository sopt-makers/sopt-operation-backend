package org.sopt.makers.operation.client.alarm;

import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_REQUEST_DATE_FORMAT;
import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_REQUEST_SCHEDULE_TIME_FORMAT;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.client.alarm.dto.AlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.eventbridge.AlarmScheduleEventBridgeBody;
import org.sopt.makers.operation.client.alarm.dto.eventbridge.AlarmScheduleEventBridgeHeader;
import org.sopt.makers.operation.client.alarm.dto.eventbridge.AlarmScheduleEventBridgeRequest;
import org.sopt.makers.operation.code.failure.AlarmFailureCode;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.AlarmException;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.CreateScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;
import software.amazon.awssdk.services.scheduler.model.UpdateScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.FlexibleTimeWindow;
import software.amazon.awssdk.services.scheduler.model.FlexibleTimeWindowMode;
import software.amazon.awssdk.services.scheduler.model.Target;

@Slf4j
@Component
@RequiredArgsConstructor
class ScheduleAlarmSender implements AlarmSender{
    private final ValueConfig valueConfig;
    private final SchedulerClient schedulerClient;
    private final ObjectMapper objectMapper;

    @Override
    public void sendAlarm(AlarmRequest alarmRequest) {
        ScheduleAlarmRequest scheduleRequest = (ScheduleAlarmRequest) alarmRequest;
        try {
            val name = generateEventName(scheduleRequest);
            val cronExpression = generateScheduleCronExpression(scheduleRequest);
            val eventJson = generateEventJson(scheduleRequest);
            val target = generateEventTarget(eventJson);

            val createScheduleRequest = generateEvent(name, target, cronExpression);
            schedulerClient.createSchedule(createScheduleRequest);
        } catch (Exception e) {
            throw new AlarmException(AlarmFailureCode.FAIL_SCHEDULE_ALARM);
        }
    }

    /**
     * 발송 전 예약 알림의 내용이나 시각을 바꾼다.
     * 스케줄 이름에 발송 시각이 들어가므로, 시각이 같으면 같은 스케줄을 덮어쓰고
     * 시각이 바뀌면 새 스케줄을 만든 뒤 옛 스케줄을 지운다.
     * 옛 스케줄 삭제가 실패하면 새 스케줄을 되돌려 두 번 발송되지 않게 한다.
     */
    void reschedule(ScheduleAlarmRequest request, LocalDateTime previousScheduleDateTime) {
        val newName = generateEventName(request);
        val previousName = generateEventName(request.alarmId(), previousScheduleDateTime);
        try {
            val cronExpression = generateScheduleCronExpression(request);
            val target = generateEventTarget(generateEventJson(request));
            if (newName.equals(previousName)) {
                try {
                    schedulerClient.updateSchedule(UpdateScheduleRequest.builder()
                            .name(newName)
                            .target(target)
                            .scheduleExpression(cronExpression)
                            .actionAfterCompletion("DELETE")
                            .flexibleTimeWindow(FlexibleTimeWindow.builder()
                                    .mode(FlexibleTimeWindowMode.OFF)
                                    .build())
                            .build());
                } catch (ResourceNotFoundException e) {
                    // 덮어쓸 스케줄이 없으면 새로 만든다. 호출하는 쪽이 발송 전(예약 시각 1분 넘게 남음)만 부르므로
                    // 이미 실행된 스케줄을 되살리는 경우는 아니다.
                    log.warn("덮어쓸 예약이 없어 새로 만듭니다. schedule={}", newName);
                    schedulerClient.createSchedule(generateEvent(newName, target, cronExpression));
                }
                return;
            }
            schedulerClient.createSchedule(generateEvent(newName, target, cronExpression));
        } catch (Exception e) {
            log.error("예약 알림 재예약 실패. alarmId={}", request.alarmId(), e);
            throw new AlarmException(AlarmFailureCode.FAIL_SCHEDULE_ALARM);
        }
        try {
            schedulerClient.deleteSchedule(DeleteScheduleRequest.builder().name(previousName).build());
        } catch (ResourceNotFoundException e) {
            // 옛 스케줄이 이미 없다. 새 스케줄만 남으면 되므로 성공으로 본다.
            log.warn("옛 예약이 이미 없습니다. schedule={}", previousName);
        } catch (RuntimeException e) {
            log.error("옛 예약 삭제 실패, 새 예약을 되돌립니다. alarmId={}", request.alarmId(), e);
            try {
                schedulerClient.deleteSchedule(DeleteScheduleRequest.builder().name(newName).build());
            } catch (RuntimeException rollbackException) {
                log.error("새 예약 되돌리기 실패. 중복 발송 위험이 있습니다. schedule={}", newName, rollbackException);
            }
            throw new AlarmException(AlarmFailureCode.FAIL_DELETE_SCHEDULE_ALARM);
        }
    }

    private CreateScheduleRequest generateEvent(String eventName, Target eventTarget, String eventCronExpression) {
        return CreateScheduleRequest.builder()
                .name(eventName)
                .target(eventTarget)
                .scheduleExpression(eventCronExpression)
                .actionAfterCompletion("DELETE")
                .flexibleTimeWindow(FlexibleTimeWindow.builder()
                        .mode(FlexibleTimeWindowMode.OFF)
                        .build())
                .build();
    }

    private Target generateEventTarget(String eventJson) {
        return Target.builder()
                .roleArn(valueConfig.getEventBridgeRoleArn())
                .arn(valueConfig.getNotificationLambdaArn())
                .input(eventJson)
                .build();
    }

    private String generateEventName(ScheduleAlarmRequest request) {
        return generateEventName(request.alarmId(), request.scheduleDateTime());
    }

    private String generateEventName(long alarmId, LocalDateTime scheduleDateTime) {
        val dateData = scheduleDateTime.toLocalDate().format(DateTimeFormatter.ofPattern(ALARM_REQUEST_DATE_FORMAT));
        val timeData = scheduleDateTime.toLocalTime().format(DateTimeFormatter.ofPattern(ALARM_REQUEST_SCHEDULE_TIME_FORMAT));
        return String.format("%s_%s_%d", dateData, timeData, alarmId);
    }

    private String generateScheduleCronExpression(ScheduleAlarmRequest request) {
        try {
            val localDateTime = request.scheduleDateTime();
            val utcDateTime = localDateTime.atZone(ZoneId.systemDefault())
                    .withZoneSameInstant(ZoneId.of("UTC"));

            return String.format("cron(%d %d %d %d ? %d)",
                    utcDateTime.getMinute(),
                    utcDateTime.getHour(),
                    utcDateTime.getDayOfMonth(),
                    utcDateTime.getMonthValue(),
                    utcDateTime.getYear());
        } catch (Exception e) {
            throw new AlarmException(AlarmFailureCode.INVALID_SCHEDULE_ALARM_FORMAT);
        }
    }

    private String generateEventJson(ScheduleAlarmRequest request) throws JsonProcessingException {
        val eventBody = convertToEventBridgeBody(request);
        val eventHeader = convertToEventBridgeHeader(request);

        val eventBridgeRequest = AlarmScheduleEventBridgeRequest.of(eventHeader, eventBody);
        return String.format("{\"detail\": %s}", objectMapper.writeValueAsString(eventBridgeRequest));
    }

    private AlarmScheduleEventBridgeHeader convertToEventBridgeHeader(ScheduleAlarmRequest request) {
        return AlarmScheduleEventBridgeHeader.builder()
                .alarmId(request.alarmId())
                .action(request.targetType().getAction().getValue())
                .xApiKey(valueConfig.getNOTIFICATION_KEY())
                .transactionId(UUID.randomUUID().toString())
                .service(valueConfig.getNOTIFICATION_HEADER_SERVICE())
                .build();
    }

    private AlarmScheduleEventBridgeBody convertToEventBridgeBody(ScheduleAlarmRequest request) {
        val deepLink = request.linkType().equals(AlarmLinkType.APP) ? request.link() : null;
        val webLink = request.linkType().equals(AlarmLinkType.WEB) ? request.link() : null;
        // 전체 발송(sendAll)은 push가 토픽으로 보내 userIds를 쓰지 않는다. 즉시 발송처럼 빼서 입력 크기를 줄인다.
        val userIds = AlarmTargetType.ALL.equals(request.targetType()) ? null : request.targets();
        return AlarmScheduleEventBridgeBody.builder()
                .userIds(userIds)
                .title(request.title())
                .content(request.content())
                .category(request.category())
                .deepLink(deepLink)
                .webLink(webLink)
                .noticeId(request.noticeId())
                .build();
    }
}
