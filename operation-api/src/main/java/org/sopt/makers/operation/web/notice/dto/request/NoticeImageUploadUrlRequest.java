package org.sopt.makers.operation.web.notice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record NoticeImageUploadUrlRequest(
        @Schema(description = "올릴 이미지들의 Content-Type. image/png, image/jpeg, image/webp", example = "[\"image/png\"]")
        @NotEmpty @Size(max = 6) List<@NotBlank String> contentTypes
) {
}
