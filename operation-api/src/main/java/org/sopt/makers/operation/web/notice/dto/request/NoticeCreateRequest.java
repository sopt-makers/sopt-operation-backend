package org.sopt.makers.operation.web.notice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.alarm.domain.AlarmType;

public record NoticeCreateRequest(
        @Schema(description = "발송 방식. INSTANT(즉시), RESERVED(예약)", example = "INSTANT")
        @NotNull AlarmType sendType,
        @Schema(description = "공지 제목. 푸시 제목으로도 쓰인다", example = "36기 OT 안내")
        @NotBlank @Size(max = 255) String title,
        @Schema(description = "공지 본문. 푸시 내용에는 앞 100자(넘으면 97자 + ...)만 쓰인다", example = "이번 주 토요일 OT가 있습니다.")
        @NotBlank String content,
        @Schema(description = "발송 대상. ALL(전체 회원), ACTIVE(활동 회원), CSV", example = "ACTIVE")
        @NotNull AlarmTargetType targetType,
        @Schema(description = "발송 파트. ACTIVE일 때 쓴다(비우면 전체). ALL 발송에는 지정하지 않는다", example = "ALL")
        AlarmTargetPart part,
        @Schema(description = "발송 기수(목록 표시·기수 필터용, 비우면 현재 기수). 활동 회원(ACTIVE) 대상은 이 값과 관계없이 현재 기수로 계산한다", example = "36")
        Integer createdGeneration,
        @Schema(description = "CSV 대상 사용자 ID 목록")
        List<String> targetList,
        @Schema(description = "링크 종류. WEB, APP, NONE", example = "NONE")
        @NotNull AlarmLinkType linkType,
        @Schema(description = "링크 주소. linkType이 WEB/APP이면 필수")
        String link,
        @Schema(description = "이미지 URL 목록(최대 6장, 순서대로 표시). presigned URL 발급 응답의 imageUrl을 넣는다")
        List<String> imageUrls,
        @Schema(description = "예약 발송 날짜(yyyy-MM-dd). RESERVED이면 필수", example = "2026-12-01")
        String postDate,
        @Schema(description = "예약 발송 시각(HH:mm). RESERVED이면 필수", example = "10:00")
        String postTime
) {
    public boolean isReserved() {
        return AlarmType.RESERVED.equals(sendType);
    }

    public AlarmTarget toTarget(int currentGeneration) {
        int generation = Objects.nonNull(createdGeneration) ? createdGeneration : currentGeneration;
        return switch (targetType) {
            case ALL -> AlarmTarget.all(generation);
            case ACTIVE -> AlarmTarget.partialForActive(
                    generation, Objects.nonNull(part) ? part : AlarmTargetPart.ALL, targetList);
            case CSV -> AlarmTarget.partialForCsv(generation, targetList);
        };
    }
}
