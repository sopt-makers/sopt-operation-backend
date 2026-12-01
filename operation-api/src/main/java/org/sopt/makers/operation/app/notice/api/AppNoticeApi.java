package org.sopt.makers.operation.app.notice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.NonNull;
import org.sopt.makers.operation.dto.BaseResponse;
import org.springframework.http.ResponseEntity;

@Tag(name = "앱 공지 관련 API")
public interface AppNoticeApi {

    @Operation(
            security = @SecurityRequirement(name = "Authorization"),
            summary = "앱 공지 상세 조회 API",
            description = "알림함에서 noticeId가 있는 항목을 눌렀을 때 호출한다. 받은 사람만 볼 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 상세 조회 성공"),
                    @ApiResponse(responseCode = "404", description = "공지가 없거나, 삭제됐거나, 볼 수 없는 공지"),
                    @ApiResponse(responseCode = "500", description = "서버 내부 오류")
            }
    )
    ResponseEntity<BaseResponse<?>> getNotice(@Parameter(hidden = true) @NonNull Principal principal, long noticeId);
}
