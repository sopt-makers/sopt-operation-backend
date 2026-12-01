package org.sopt.makers.operation.web.notice.service;

import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_SCHEDULE_FORMAT;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_SCHEDULE_TIME;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_SEND_TYPE;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_TARGET;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.NOTICE_ALREADY_SENT;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.NOTICE_SENDING_SOON;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.NOT_FOUND_NOTICE;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.client.alarm.AlarmManager;
import org.sopt.makers.operation.client.alarm.dto.InstantAlarmRequest;
import org.sopt.makers.operation.client.alarm.dto.ScheduleAlarmRequest;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.notice.domain.Notice;
import org.sopt.makers.operation.notice.repository.NoticeRepository;
import org.sopt.makers.operation.web.alarm.service.AlarmTargetResolver;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeImageUploadUrlRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.sopt.makers.operation.web.notice.dto.response.NoticeCreateResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeGetResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeImageUploadUrlResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeListGetResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임원진 공지. 공지(본문·이미지)와 발송(alarms)을 함께 다룬다.
 * 외부 호출(push, EventBridge)은 기존 알림과 같이 트랜잭션 안에서 하고, 실패하면 DB 변경을 롤백한다.
 */
@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {
    /**
     * 알림 예약과 같은 형식(yyyy-MM-dd, HH:mm)이지만 STRICT로 해석한다.
     * 기본(SMART)은 2027-02-30을 02-28로 바꿔 다른 날짜에 예약한다. STRICT에서 연도는 uuuu여야 한다.
     */
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    /** 발송 직전에는 예약 변경이 EventBridge 실행과 겹칠 수 있어 수정·삭제를 막는다. */
    private static final long LOCKED_MINUTES_BEFORE_SEND = 1;
    /** 푸시 본문 최대 길이(코드포인트). makers의 CONTENT_MAX_LENGTH와 같다. */
    static final int PUSH_CONTENT_MAX_LENGTH = 100;
    private static final String ELLIPSIS = "...";

    private final NoticeRepository noticeRepository;
    private final AlarmRepository alarmRepository;
    private final AlarmTargetResolver alarmTargetResolver;
    private final AlarmManager alarmManager;
    private final NoticeImageStorage noticeImageStorage;
    private final ValueConfig valueConfig;

    @Override
    public NoticeImageUploadUrlResponse createImageUploadUrls(NoticeImageUploadUrlRequest request) {
        return new NoticeImageUploadUrlResponse(request.contentTypes().stream()
                .map(noticeImageStorage::createUploadUrl)
                .toList());
    }

    @Override
    @Transactional
    public NoticeCreateResponse createNotice(NoticeCreateRequest request) {
        noticeImageStorage.validate(request.imageUrls());
        validateTarget(request);
        LocalDateTime intendedAt = request.isReserved()
                ? requireSchedulable(
                        parseSchedule(request.postDate(), request.postTime())
                                .orElseThrow(() -> new NoticeException(INVALID_NOTICE_SEND_TYPE)),
                        LocalDateTime.now())
                : null;

        Notice notice = noticeRepository.save(Notice.create(
                request.title(), request.content(), request.linkType(), request.link(), request.imageUrls()));

        AlarmTarget target = request.toTarget(valueConfig.getGENERATION());
        target.setTargetIds(alarmTargetResolver.resolveTargetIds(target));
        AlarmContent pushContent = toPushContent(notice);

        if (request.isReserved()) {
            Alarm alarm = Alarm.scheduled(target, pushContent, intendedAt);
            alarm.linkNotice(notice.getId());
            alarmRepository.save(alarm);
            // 외부 호출 전에 flush한다. 공지 행은 IDENTITY라 save() 때 들어가지만, notice_images(@ElementCollection)는 flush 때 들어간다.
            alarmRepository.flush();
            alarmManager.sendSchedule(ScheduleAlarmRequest.of(alarm));
        } else {
            Alarm alarm = Alarm.instant(target, pushContent);
            alarm.linkNotice(notice.getId());
            // 저장을 먼저 한다. push가 noticeId를 가지고 나가야 앱 알림함이 공지를 가리킬 수 있다.
            // 외부 호출 전에 flush한다. 공지 행은 IDENTITY라 save() 때 들어가지만, notice_images(@ElementCollection)는 flush 때 들어간다.
            alarmRepository.save(alarm);
            alarmRepository.flush();
            alarmManager.sendInstant(InstantAlarmRequest.of(alarm));
            alarm.updateStatusToComplete(LocalDateTime.now());
        }
        return new NoticeCreateResponse(notice.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public NoticeGetResponse getNotice(long noticeId) {
        Notice notice = findNotice(noticeId);
        return NoticeGetResponse.of(notice, findAlarm(noticeId), LocalDateTime.now());
    }

    @Override
    @Transactional(readOnly = true)
    public NoticeListGetResponse getNotices(Integer generation, AlarmStatus status, Pageable pageable) {
        LocalDateTime now = LocalDateTime.now();
        return NoticeListGetResponse.of(
                noticeRepository.findOrderByCreatedAt(generation, status, now, pageable),
                noticeRepository.count(generation, status, now),
                now);
    }

    @Override
    @Transactional
    public void updateNotice(long noticeId, NoticeUpdateRequest request) {
        Notice notice = findNotice(noticeId);
        Alarm alarm = findAlarm(noticeId);
        noticeImageStorage.validate(request.imageUrls());
        LocalDateTime now = LocalDateTime.now();
        rejectIfSendingSoon(alarm, now);
        // 수정 폼이 기존 일시를 그대로 보내도 변경으로 보지 않는다. 즉시 발송은 intendedAt에 초가 있어 분 단위로 비교한다.
        Optional<LocalDateTime> requestedAt = parseSchedule(request.postDate(), request.postTime());
        boolean scheduleChanged = requestedAt
                .filter(at -> !at.equals(alarm.getIntendedAt().truncatedTo(ChronoUnit.MINUTES)))
                .isPresent();

        if (!alarm.isWaitingToSend(now)) {
            if (scheduleChanged) {
                throw new NoticeException(NOTICE_ALREADY_SENT);
            }
            // 발송 후에는 공지 본문만 바꾼다. 이미 나간 푸시 문구(alarms)는 그대로 둔다.
            updateNoticeContent(notice, request);
            return;
        }

        LocalDateTime previousIntendedAt = alarm.getIntendedAt();
        LocalDateTime intendedAt = scheduleChanged
                ? requireSchedulable(requestedAt.get(), now)
                : previousIntendedAt;
        updateNoticeContent(notice, request);
        alarm.reschedule(toPushContent(notice), intendedAt);
        // DB 변경을 먼저 반영한다. 외부 예약을 바꾼 뒤에는 커밋만 남아, 둘이 어긋날 수 있는 경우가 줄어든다.
        alarmRepository.flush();
        alarmManager.reschedule(ScheduleAlarmRequest.of(alarm), previousIntendedAt);
    }

    @Override
    @Transactional
    public void deleteNotice(long noticeId) {
        Notice notice = findNotice(noticeId);
        Alarm alarm = findAlarm(noticeId);
        LocalDateTime now = LocalDateTime.now();
        rejectIfSendingSoon(alarm, now);

        notice.delete(now);
        if (alarm.isWaitingToSend(now)) {
            // 발송 전이면 나간 기록이 없으므로 발송 정보와 예약을 지운다. 발송 후면 이력으로 남긴다.
            alarmRepository.delete(alarm);
            alarmRepository.flush();
            alarmManager.deleteSchedule(alarm.getId(), alarm.getIntendedAt());
        }
    }

    /**
     * 발송까지 1분 이하가 남은 예약은 수정·삭제를 막는다.
     * 이때 발송 후로 보고 본문만 바꾸면, 곧 나갈 푸시에는 옛 문구가 남는다.
     */
    private static void rejectIfSendingSoon(Alarm alarm, LocalDateTime now) {
        if (alarm.isWaitingToSend(now) && !alarm.isWaitingToSend(now.plusMinutes(LOCKED_MINUTES_BEFORE_SEND))) {
            throw new NoticeException(NOTICE_SENDING_SOON);
        }
    }

    private void updateNoticeContent(Notice notice, NoticeUpdateRequest request) {
        notice.update(
                request.title(), request.content(), request.linkType(), request.link(), request.imageUrls());
    }

    private Notice findNotice(long noticeId) {
        return noticeRepository.findByIdAndDeletedAtIsNull(noticeId)
                .orElseThrow(() -> new NoticeException(NOT_FOUND_NOTICE));
    }

    private Alarm findAlarm(long noticeId) {
        return alarmRepository.findByNoticeId(noticeId)
                .orElseThrow(() -> new NoticeException(NOT_FOUND_NOTICE));
    }

    /**
     * 푸시 문구는 공지 제목과 본문 앞부분으로 채운다. 카테고리는 공식 공지(OFFICIAL_NOTICE)다.
     * 본문은 {@link #PUSH_CONTENT_MAX_LENGTH}자로 자른다. 전체 본문은 앱의 공지 상세에서 본다.
     */
    private static AlarmContent toPushContent(Notice notice) {
        String pushBody = abbreviateForPush(notice.getContent());
        return switch (notice.getLinkType()) {
            case WEB -> AlarmContent.withWebLink(
                    notice.getTitle(), pushBody, AlarmCategory.OFFICIAL_NOTICE, notice.getLinkPath());
            case APP -> AlarmContent.withAppLink(
                    notice.getTitle(), pushBody, AlarmCategory.OFFICIAL_NOTICE, notice.getLinkPath());
            case NONE -> AlarmContent.withoutLink(notice.getTitle(), pushBody, AlarmCategory.OFFICIAL_NOTICE);
        };
    }

    /**
     * 넘으면 앞 97자 + "..." (makers 커뮤니티·질문 알림과 같은 규칙).
     * APNs·FCM 페이로드 한도(약 4KB)를 넘으면 전원에게 발송이 실패할 수 있다.
     * 이모지처럼 두 char로 된 문자가 반으로 잘리지 않게 코드포인트 단위로 센다.
     */
    static String abbreviateForPush(String content) {
        if (content.codePointCount(0, content.length()) <= PUSH_CONTENT_MAX_LENGTH) {
            return content;
        }
        int end = content.offsetByCodePoints(0, PUSH_CONTENT_MAX_LENGTH - ELLIPSIS.length());
        return content.substring(0, end) + ELLIPSIS;
    }

    /** 일시 필드가 둘 다 없으면 empty, 하나만 있으면 거절한다. */
    private static Optional<LocalDateTime> parseSchedule(String postDate, String postTime) {
        if (Objects.isNull(postDate) && Objects.isNull(postTime)) {
            return Optional.empty();
        }
        if (Objects.isNull(postDate) || Objects.isNull(postTime)) {
            throw new NoticeException(INVALID_NOTICE_SEND_TYPE);
        }
        try {
            return Optional.of(LocalDateTime.of(
                    LocalDate.parse(postDate, DATE_FORMATTER), LocalTime.parse(postTime, TIME_FORMATTER)));
        } catch (DateTimeParseException e) {
            throw new NoticeException(INVALID_NOTICE_SCHEDULE_FORMAT);
        }
    }

    /**
     * 예약 시각은 발송 직전 잠금 구간(1분) 뒤여야 한다.
     * 더 가까우면 EventBridge 생성이 끝날 때 cron 시각이 지나 발송되지 않을 수 있고, 만들자마자 잠금 구간에 들어간다.
     */
    private static LocalDateTime requireSchedulable(LocalDateTime intendedAt, LocalDateTime now) {
        if (!intendedAt.isAfter(now.plusMinutes(LOCKED_MINUTES_BEFORE_SEND))) {
            throw new NoticeException(INVALID_NOTICE_SCHEDULE_TIME);
        }
        return intendedAt;
    }

    /**
     * 새 API라 기존 알림보다 엄격하게 받는다.
     * CSV는 대상이 있어야 하고, 전체 발송(ALL)은 파트와 관계없이 전원에게 나가므로 파트를 지정하면 거절한다.
     */
    private static void validateTarget(NoticeCreateRequest request) {
        boolean emptyCsv = request.targetType() == AlarmTargetType.CSV
                && (Objects.isNull(request.targetList()) || request.targetList().isEmpty());
        boolean partForAll = request.targetType() == AlarmTargetType.ALL
                && Objects.nonNull(request.part()) && request.part() != AlarmTargetPart.ALL;
        if (emptyCsv || partForAll) {
            throw new NoticeException(INVALID_NOTICE_TARGET);
        }
    }
}
