package org.sopt.makers.operation.web.notice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record NoticeImageUploadUrlResponse(List<UploadUrl> images) {

    public record UploadUrl(
            @Schema(description = "PUT으로 업로드할 presigned URL. 20분간 유효하고, 요청한 Content-Type 헤더를 같이 보내야 한다")
            String uploadUrl,
            @Schema(description = "업로드 뒤 공지 작성·수정 요청의 imageUrls에 넣을 주소")
            String imageUrl,
            String contentType
    ) {
    }
}
