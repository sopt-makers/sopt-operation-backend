package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.alarm.repository.NoticeReminderSummary;
import org.sopt.makers.operation.notice.repository.NoticeWithAlarm;

public record NoticeListGetResponse(
        List<NoticeSummaryResponse> notices,
        int totalCount
) {
    public static NoticeListGetResponse of(
            List<NoticeWithAlarm> rows, Map<Long, NoticeReminderSummary> reminders, int totalCount,
            LocalDateTime now
    ) {
        return new NoticeListGetResponse(
                rows.stream()
                        .map(row -> NoticeSummaryResponse.of(
                                row, reminders.getOrDefault(row.notice().getId(), NoticeReminderSummary.NONE), now))
                        .toList(),
                totalCount);
    }

    public record NoticeSummaryResponse(
            long id,
            String title,
            @Schema(description = "공지 본문(목록 미리보기)")
            String content,
            @Schema(description = NoticeGetResponse.STATUS_DESCRIPTION)
            AlarmStatus status,
            AlarmType sendType,
            AlarmTargetType targetType,
            AlarmTargetPart targetPart,
            Integer targetGeneration,
            @Schema(description = NoticeGetResponse.TARGET_COUNT_DESCRIPTION)
            Integer targetCount,
            @Schema(description = NoticeGetResponse.READ_COUNT_DESCRIPTION)
            Long readCount,
            LocalDateTime intendedAt,
            @Schema(description = NoticeGetResponse.SEND_AT_DESCRIPTION)
            LocalDateTime sendAt,
            @Schema(description = NoticeGetResponse.EDITED_AFTER_SEND_DESCRIPTION)
            boolean editedAfterSend,
            @Schema(description = NoticeGetResponse.REMINDER_COUNT_DESCRIPTION)
            long reminderCount,
            @Schema(description = NoticeGetResponse.LAST_REMINDED_AT_DESCRIPTION)
            LocalDateTime lastRemindedAt,
            LocalDateTime createdAt
    ) {
        private static NoticeSummaryResponse of(
                NoticeWithAlarm row, NoticeReminderSummary reminders, LocalDateTime now
        ) {
            var notice = row.notice();
            var alarm = row.alarm();
            return new NoticeSummaryResponse(
                    notice.getId(),
                    notice.getTitle(),
                    notice.getContent(),
                    alarm.statusAt(now),
                    alarm.getType(),
                    alarm.getTarget().getTargetType(),
                    alarm.getTarget().getTargetPart(),
                    alarm.getTarget().getGeneration(),
                    NoticeGetResponse.targetCountOf(alarm.getTarget()),
                    null,
                    alarm.getIntendedAt(),
                    alarm.getSendAt(),
                    NoticeGetResponse.isEditedAfterSend(notice, alarm, now),
                    reminders.count(),
                    reminders.lastRemindedAt(),
                    notice.getCreatedAt()
            );
        }
    }
}
