package org.sopt.makers.operation.web.notice.service;

import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_IMAGE_TYPE;
import static org.sopt.makers.operation.code.failure.NoticeFailureCode.INVALID_NOTICE_IMAGE_URL;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.client.s3.S3Service;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.web.notice.dto.response.NoticeImageUploadUrlResponse.UploadUrl;
import org.springframework.stereotype.Component;

/**
 * 공지 이미지 저장소. 배너와 같은 버킷의 notice-images/ 경로를 쓴다.
 * DB에는 S3 절대 URL을 저장한다. 공지를 수정·삭제해도 S3 파일은 지우지 않는다.
 * 그래서 한 URL을 여러 공지가 써도 다른 공지가 깨지지 않는다.
 */
@Component
@RequiredArgsConstructor
public class NoticeImageStorage {
    static final String IMAGE_DIRECTORY = "notice-images/";
    /** {@link #createUploadUrl}이 만드는 파일 이름: UUID + 확장자. */
    private static final String ISSUED_FILE_NAME =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|webp)";
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/webp", "webp"
    );

    private final S3Service s3Service;
    private final ValueConfig valueConfig;

    public UploadUrl createUploadUrl(String contentType) {
        String extension = EXTENSIONS.get(contentType);
        if (Objects.isNull(extension)) {
            throw new NoticeException(INVALID_NOTICE_IMAGE_TYPE);
        }
        String bucket = valueConfig.getBannerBucket();
        String key = IMAGE_DIRECTORY + UUID.randomUUID() + "." + extension;
        return new UploadUrl(
                s3Service.createPreSignedUrlForPutObject(bucket, key, contentType),
                s3Service.getUrl(bucket, key),
                contentType
        );
    }

    /**
     * 업로드 URL 발급과 같은 형식(우리 버킷의 notice-images/&lt;uuid&gt;.&lt;확장자&gt;)만 받는다. 중복도 거절한다.
     * 실제로 발급했는지·업로드했는지까지는 확인하지 않는다. 형식만 맞추면 경로 조작(../ 등)은 막힌다.
     */
    public void validate(List<String> imageUrls) {
        if (Objects.isNull(imageUrls) || imageUrls.isEmpty()) {
            return;
        }
        Pattern issuedUrl = Pattern.compile(Pattern.quote(imageUrlPrefix()) + ISSUED_FILE_NAME);
        boolean invalid = imageUrls.stream()
                .anyMatch(url -> Objects.isNull(url) || !issuedUrl.matcher(url).matches());
        if (invalid || new HashSet<>(imageUrls).size() != imageUrls.size()) {
            throw new NoticeException(INVALID_NOTICE_IMAGE_URL);
        }
    }



    private String imageUrlPrefix() {
        return s3Service.getUrl(valueConfig.getBannerBucket(), IMAGE_DIRECTORY);
    }
}
