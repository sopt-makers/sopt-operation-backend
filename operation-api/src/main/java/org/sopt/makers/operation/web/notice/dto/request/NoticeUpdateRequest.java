package org.sopt.makers.operation.web.notice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;

/**
 * 공지 수정. 발송 대상은 바꿀 수 없다.
 * 발송 전이면 본문·이미지·링크와 함께 푸시 문구(제목·본문)와 발송 일시도 바뀐다.
 * 발송 후면 본문·이미지·링크만 바뀐다. 발송 일시는 기존 값과 다를 때만 거절하므로, 폼이 기존 값을 그대로 보내도 된다.
 */
public record NoticeUpdateRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank String content,
        @NotNull AlarmLinkType linkType,
        String link,
        @Schema(description = "최종 이미지 URL 목록(최대 6장). 빠진 이미지는 삭제된다")
        List<String> imageUrls,
        @Schema(description = "예약 발송 날짜(yyyy-MM-dd). 발송 전 공지의 일시를 바꿀 때만 보낸다")
        String postDate,
        @Schema(description = "예약 발송 시각(HH:mm). 발송 전 공지의 일시를 바꿀 때만 보낸다")
        String postTime
) {
}
