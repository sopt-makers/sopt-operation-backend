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
 * 발송 후면 본문·이미지·링크만 바뀐다. 발송 후 공지에 일시를 보내면 값과 관계없이 거절한다(발송 완료 공지의 수정 폼은 일시를 보내지 않는다).
 * 발송 전 공지는 기존 일시를 그대로 보내도 변경으로 보지 않는다.
 */
public record NoticeUpdateRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank String content,
        @NotNull AlarmLinkType linkType,
        String link,
        @Schema(description = "최종 이미지 URL 목록(최대 6장). 빠진 이미지는 삭제된다")
        List<String> imageUrls,
        @Schema(description = "예약 발송 날짜(yyyy-MM-dd). 발송 전 공지에만 보낸다")
        String postDate,
        @Schema(description = "예약 발송 시각(HH:mm). 발송 전 공지에만 보낸다(08:00~20:59)")
        String postTime
) {
}
