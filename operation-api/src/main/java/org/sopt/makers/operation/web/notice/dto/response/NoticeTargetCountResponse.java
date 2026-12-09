package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record NoticeTargetCountResponse(
        @Schema(description = "발송 대상 인원. 전체 발송(ALL)은 서버가 수신자 수를 정할 수 없어 null")
        Integer targetCount
) {
}
