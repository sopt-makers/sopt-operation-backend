package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.sopt.makers.operation.notice.domain.Notice;

/** 어드민 공지 상세. 수정 폼에 그대로 채울 수 있도록 enum은 이름으로 내려준다. */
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
        LocalDateTime intendedAt,
        @Schema(description = SEND_AT_DESCRIPTION)
        LocalDateTime sendAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    static final String STATUS_DESCRIPTION = "조회 시각 기준 상태. 예약 시각이 지난 예약은 push의 상태 콜백이 없어도 COMPLETED로 준다";
    static final String SEND_AT_DESCRIPTION =
            "push가 발송 완료를 알려 온 시각. status가 COMPLETED인데 null이면 발송 확인이 안 된 것이다(콜백 지연·실패, push 거절 등)";

    /** status는 조회 시각 기준이다. 예약 시각이 지난 예약은 상태 콜백이 없어도 COMPLETED로 준다. */
    public static NoticeGetResponse of(Notice notice, Alarm alarm, LocalDateTime now) {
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
                alarm.getIntendedAt(),
                alarm.getSendAt(),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }

    /** displayOrder는 1부터. DB의 notice_images.display_order와 같은 값이다. */
    public record NoticeImageResponse(String url, int displayOrder) {
        public static List<NoticeImageResponse> listOf(List<String> imageUrls) {
            return IntStream.range(0, imageUrls.size())
                    .mapToObj(index -> new NoticeImageResponse(imageUrls.get(index), index + 1))
                    .toList();
        }
    }
}
