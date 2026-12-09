package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import org.sopt.makers.operation.admin.domain.Admin;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.alarm.repository.NoticeReminderSummary;
import org.sopt.makers.operation.notice.domain.Notice;

/** 어드민 공지 상세. 수정 폼에 그대로 채울 수 있도록 enum은 이름으로 내려준다. 발송 정보는 첫 발송 기준이다. */
public record NoticeGetResponse(
        long id,
        String title,
        String content,
        AlarmLinkType linkType,
        String link,
        List<NoticeImageResponse> images,
        @Schema(description = STATUS_DESCRIPTION)
        AlarmStatus status,
        AlarmType sendType,
        AlarmTargetType targetType,
        AlarmTargetPart targetPart,
        Integer targetGeneration,
        @Schema(description = TARGET_COUNT_DESCRIPTION)
        Integer targetCount,
        @Schema(description = READ_COUNT_DESCRIPTION)
        Long readCount,
        LocalDateTime intendedAt,
        @Schema(description = SEND_AT_DESCRIPTION)
        LocalDateTime sendAt,
        @Schema(description = EDITED_AFTER_SEND_DESCRIPTION)
        boolean editedAfterSend,
        @Schema(description = REMINDER_COUNT_DESCRIPTION)
        long reminderCount,
        @Schema(description = LAST_REMINDED_AT_DESCRIPTION)
        LocalDateTime lastRemindedAt,
        @Schema(description = "작성한 관리자. 2차 이전 공지나 지워진 계정이면 null")
        NoticeAdminResponse createdBy,
        @Schema(description = "마지막으로 내용을 수정한 관리자. 작성 때는 작성자와 같다. 2차 이전 공지나 지워진 계정이면 null. "
                + "수정 이력이 있는지는 updatedAt != createdAt으로 판단한다(작성 때 둘은 같은 값이다)")
        NoticeAdminResponse updatedBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    static final String STATUS_DESCRIPTION = "조회 시각 기준 상태. 예약 시각이 지난 예약은 push의 상태 콜백이 없어도 COMPLETED로 준다";
    static final String SEND_AT_DESCRIPTION =
            "push가 발송 완료를 알려 온 시각. status가 COMPLETED인데 null이면 발송 확인이 안 된 것이다(콜백 지연·실패, push 거절 등)";
    static final String TARGET_COUNT_DESCRIPTION = "발송 대상 인원(저장한 대상 수). 전체 발송(ALL)은 서버가 수신자 수를 정할 수 없어 null";
    static final String READ_COUNT_DESCRIPTION = "확인 인원. 레거시 operation은 앱 알림함의 읽음 여부를 볼 수 없어 항상 null";
    static final String EDITED_AFTER_SEND_DESCRIPTION = "첫 발송이 나간 뒤 공지 내용을 수정했는지(updatedAt > intendedAt). 리마인드는 수정으로 보지 않는다";
    static final String REMINDER_COUNT_DESCRIPTION = "리마인드 발송 횟수";
    static final String LAST_REMINDED_AT_DESCRIPTION = "마지막 리마인드 시각. 리마인드가 없으면 null";

    /** status는 조회 시각 기준이다. 예약 시각이 지난 예약은 상태 콜백이 없어도 COMPLETED로 준다. */
    public static NoticeGetResponse of(
            Notice notice, Alarm alarm, NoticeReminderSummary reminders, Admin createdBy, Admin updatedBy,
            LocalDateTime now
    ) {
        return new NoticeGetResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getLinkType(),
                notice.getLinkPath(),
                NoticeImageResponse.listOf(notice.getImageUrls()),
                alarm.statusAt(now),
                alarm.getType(),
                alarm.getTarget().getTargetType(),
                alarm.getTarget().getTargetPart(),
                alarm.getTarget().getGeneration(),
                targetCountOf(alarm.getTarget()),
                null,
                alarm.getIntendedAt(),
                alarm.getSendAt(),
                isEditedAfterSend(notice, alarm, now),
                reminders.count(),
                reminders.lastRemindedAt(),
                NoticeAdminResponse.of(createdBy),
                NoticeAdminResponse.of(updatedBy),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }

    /** 전체 발송(ALL)은 push가 토픽으로 앱 사용자 전원에게 보내므로 저장한 대상 수가 실제 수신자 수가 아니다. */
    static Integer targetCountOf(AlarmTarget target) {
        if (AlarmTargetType.ALL.equals(target.getTargetType()) || Objects.isNull(target.getTargetIds())) {
            return null;
        }
        return target.getTargetIds().size();
    }

    /** 첫 발송이 나간 뒤 공지를 고쳤는지. 즉시 발송도 intendedAt이 발송 시각이다. */
    static boolean isEditedAfterSend(Notice notice, Alarm alarm, LocalDateTime now) {
        return alarm.isSent(now)
                && Objects.nonNull(notice.getUpdatedAt())
                && notice.getUpdatedAt().isAfter(alarm.getIntendedAt());
    }

    /** displayOrder는 1부터. DB의 notice_images.display_order와 같은 값이다. */
    public record NoticeImageResponse(String url, int displayOrder) {
        public static List<NoticeImageResponse> listOf(List<String> imageUrls) {
            return IntStream.range(0, imageUrls.size())
                    .mapToObj(index -> new NoticeImageResponse(imageUrls.get(index), index + 1))
                    .toList();
        }
    }

    public record NoticeAdminResponse(long id, String name) {
        static NoticeAdminResponse of(Admin admin) {
            return Objects.isNull(admin) ? null : new NoticeAdminResponse(admin.getId(), admin.getName());
        }
    }
}
