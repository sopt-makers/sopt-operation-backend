package org.sopt.makers.operation.app.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.notice.domain.Notice;

/**
 * 앱 공지 상세. makers-backend로 전환한 뒤에도 같은 경로·형식으로 제공한다.
 * 필드를 바꾸면 makers 구현과 앱팀 계약을 함께 바꿔야 한다(docs/notice-plan.md).
 */
public record AppNoticeGetResponse(
        long id,
        String title,
        String content,
        @Schema(description = "WEB, APP, NONE")
        AlarmLinkType linkType,
        @Schema(description = "linkType이 NONE이면 null")
        String link,
        @Schema(description = "displayOrder 오름차순")
        List<ImageResponse> images,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static AppNoticeGetResponse of(Notice notice) {
        return new AppNoticeGetResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getLinkType(),
                notice.getLinkPath(),
                ImageResponse.listOf(notice.getImageUrls()),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }

    /** displayOrder는 1부터. */
    public record ImageResponse(String url, int displayOrder) {
        private static List<ImageResponse> listOf(List<String> imageUrls) {
            return IntStream.range(0, imageUrls.size())
                    .mapToObj(index -> new ImageResponse(imageUrls.get(index), index + 1))
                    .toList();
        }
    }
}
