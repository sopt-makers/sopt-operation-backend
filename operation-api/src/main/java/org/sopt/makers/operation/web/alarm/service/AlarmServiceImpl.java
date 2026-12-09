package org.sopt.makers.operation.web.alarm.service;

import static org.sopt.makers.operation.code.failure.AlarmFailureCode.INVALID_ALARM_FAILURE_CALLBACK;
import static org.sopt.makers.operation.code.failure.AlarmFailureCode.INVALID_OFFICIAL_NOTICE_CATEGORY;
import static org.sopt.makers.operation.code.failure.AlarmFailureCode.NOT_DELETABLE_NOTICE_ALARM;
import static org.sopt.makers.operation.code.failure.AlarmFailureCode.NOT_FOUND_ALARM;
import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_RESPONSE_DATE_FORMAT;
import static org.sopt.makers.operation.constant.AlarmConstant.ALARM_RESPONSE_TIME_FORMAT;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.RequiredArgsConstructor;
import lombok.val;

import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.client.alarm.dto.InstantAlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;

import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.exception.AlarmException;

import org.sopt.makers.operation.web.alarm.dto.request.AlarmInstantSendRequest;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmScheduleSendRequest;
import org.sopt.makers.operation.web.alarm.dto.request.AlarmScheduleStatusUpdateRequest;
import org.sopt.makers.operation.web.alarm.dto.response.AlarmGetResponse;
import org.sopt.makers.operation.web.alarm.dto.response.AlarmCreateResponse;
import org.sopt.makers.operation.web.alarm.dto.response.AlarmListGetResponse;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AlarmServiceImpl implements AlarmService {
    private static final String DATETIME_FORMAT = String.join(" ", ALARM_RESPONSE_DATE_FORMAT, ALARM_RESPONSE_TIME_FORMAT);

    private final AlarmRepository alarmRepository;
    private final AlarmTargetResolver alarmTargetResolver;
    private final AlarmManager alarmManager;

    @Override
    @Transactional
    public AlarmCreateResponse sendInstantAlarm(AlarmInstantSendRequest request) {
        val alarm = request.toEntity();
        rejectOfficialNoticeCategory(alarm);
        val alarmTarget = alarm.getTarget();

        alarmTarget.setTargetIds(alarmTargetResolver.resolveTargetIds(alarmTarget));

        val alarmRequest = InstantAlarmRequest.of(alarm);

        alarmManager.sendInstant(alarmRequest);
        alarm.updateStatusToComplete(LocalDateTime.now());
        val savedAlarm = alarmRepository.save(alarm);
        return AlarmCreateResponse.of(savedAlarm);
    }

    @Override
    @Transactional
    public AlarmCreateResponse sendScheduleAlarm(AlarmScheduleSendRequest request) {
        val alarm = request.toEntity();
        rejectOfficialNoticeCategory(alarm);
        val alarmTarget = alarm.getTarget();
        alarmTarget.setTargetIds(alarmTargetResolver.resolveTargetIds(alarmTarget));
        val savedAlarm = alarmRepository.save(alarm);

        val scheduleAlarmRequest = ScheduleAlarmRequest.of(savedAlarm);
        alarmManager.sendSchedule(scheduleAlarmRequest);

        return AlarmCreateResponse.of(savedAlarm);
    }

    @Override
    @Transactional(readOnly = true)
    public AlarmGetResponse getAlarm(long alarmId) {
        val alarm = findAlarm(alarmId);
        return AlarmGetResponse.of(alarm);
    }

    @Override
    @Transactional(readOnly = true)
    public AlarmListGetResponse getAlarms(Integer generation, AlarmStatus status, Pageable pageable) {
        val alarms = alarmRepository.findOrderByCreatedDate(generation, status, pageable);
        val totalCount = alarmRepository.count(generation, status);
        return AlarmListGetResponse.of(alarms, totalCount);
    }

    // 외부 API 호출이 트랜잭션 지연 및 성능 저하를 유발할 수 있으나,
    // 현재는 도메인 정책상 정합성을 우선시하기 위해 외부 API 호출을 트랜잭션 내에서 함께 처리합니다.
    // 향후 보상 트랜잭션 또는 비동기 처리를 고려할 수 있습니다.
    // @sung-silver
    @Override
    @Transactional
    public void deleteAlarm(long alarmId) {
        val alarm = findAlarm(alarmId);
        if (alarm.isNoticeAlarm()) {
            throw new AlarmException(NOT_DELETABLE_NOTICE_ALARM);
        }
        val isScheduledAlarm = alarm.getStatus().equals(AlarmStatus.SCHEDULED);

        alarmRepository.delete(alarm);
        if (isScheduledAlarm) {
            alarmManager.deleteSchedule(alarmId, alarm.getIntendedAt());
        }
    }

    @Override
    @Transactional
    public void updateScheduleAlarm(long alarmId, AlarmScheduleStatusUpdateRequest request) {
        val alarm = findAlarm(alarmId);
        val sendAtDateTime = LocalDateTime.parse(request.sendAt(), DateTimeFormatter.ofPattern(DATETIME_FORMAT));
        alarm.updateStatusToComplete(sendAtDateTime);
    }

    /**
     * push가 예약 발송 실패(전원 실패, 토큰 보유 대상 0명, 처리 중 예외)를 알려 올 때 부른다.
     * 예약 시각이 지났고 성공 콜백을 받지 않은 예약 발송(리마인드 제외)만 받는다({@link Alarm#canReceiveFailureCallback}).
     * 이미 FAILED여도 그대로 성공으로 본다(콜백 재시도). FAILED인 공지 발송은 앱 상세가 404이고 리마인드할 수 없다.
     */
    @Override
    @Transactional
    public void updateAlarmStatusToFailed(long alarmId) {
        val alarm = findAlarm(alarmId);
        if (!alarm.canReceiveFailureCallback(LocalDateTime.now())) {
            throw new AlarmException(INVALID_ALARM_FAILURE_CALLBACK);
        }
        alarm.updateStatusToFailed();
    }

    /**
     * 일반 알림으로 공식 공지 카테고리를 보내면 noticeId가 없는 공식 공지가 생겨 앱에서 열 수 없다.
     */
    private static void rejectOfficialNoticeCategory(Alarm alarm) {
        if (AlarmCategory.OFFICIAL_NOTICE.equals(alarm.getContent().getCategory())) {
            throw new AlarmException(INVALID_OFFICIAL_NOTICE_CATEGORY);
        }
    }

    private Alarm findAlarm(long id) {
        return alarmRepository.findById(id)
                .orElseThrow(() -> new AlarmException(NOT_FOUND_ALARM));
    }
}
