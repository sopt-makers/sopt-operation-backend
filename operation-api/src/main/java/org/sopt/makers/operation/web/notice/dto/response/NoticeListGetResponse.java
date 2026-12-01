package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.notice.repository.NoticeWithAlarm;

public record NoticeListGetResponse(
        List<NoticeSummaryResponse> notices,
        int totalCount
) {
    public static NoticeListGetResponse of(List<NoticeWithAlarm> rows, int totalCount, LocalDateTime now) {
        return new NoticeListGetResponse(
                rows.stream().map(row -> NoticeSummaryResponse.of(row, now)).toList(), totalCount);
    }

    public record NoticeSummaryResponse(
            long id,
            String title,
            @Schema(description = NoticeGetResponse.STATUS_DESCRIPTION)
            AlarmStatus status,
            AlarmType sendType,
            AlarmTargetType targetType,
            AlarmTargetPart targetPart,
            Integer targetGeneration,
            LocalDateTime intendedAt,
            @Schema(description = NoticeGetResponse.SEND_AT_DESCRIPTION)
            LocalDateTime sendAt,
            LocalDateTime createdAt
    ) {
        private static NoticeSummaryResponse of(NoticeWithAlarm row, LocalDateTime now) {
            var notice = row.notice();
            var alarm = row.alarm();
            return new NoticeSummaryResponse(
                    notice.getId(),
                    notice.getTitle(),
                    alarm.statusAt(now),
                    alarm.getType(),
                    alarm.getTarget().getTargetType(),
                    alarm.getTarget().getTargetPart(),
                    alarm.getTarget().getGeneration(),
                    alarm.getIntendedAt(),
                    alarm.getSendAt(),
                    notice.getCreatedAt()
            );
        }
    }
}
