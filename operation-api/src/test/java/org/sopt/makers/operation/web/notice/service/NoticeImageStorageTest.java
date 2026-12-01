package org.sopt.makers.operation.web.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.makers.operation.client.s3.S3Service;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.NoticeException;

@ExtendWith(MockitoExtension.class)
class NoticeImageStorageTest {

    private static final String BUCKET = "bucket";
    private static final String PREFIX = "https://bucket.s3.ap-northeast-2.amazonaws.com/notice-images/";
    private static final String UUID_PNG = "0f8fad5b-d9cb-469f-a165-70867728950e.png";
    private static final String UUID_JPG = "7c9e6679-7425-40de-944b-e07fc1f90ae7.jpg";

    @Mock private S3Service s3Service;
    @Mock private ValueConfig valueConfig;

    @InjectMocks
    private NoticeImageStorage noticeImageStorage;

    @BeforeEach
    void setUp() {
        lenient().when(valueConfig.getBannerBucket()).thenReturn(BUCKET);
        lenient().when(s3Service.getUrl(BUCKET, "notice-images/")).thenReturn(PREFIX);
    }

    @Test
    void 발급_형식의_URL은_통과한다() {
        assertThatCode(() -> noticeImageStorage.validate(List.of(PREFIX + UUID_PNG, PREFIX + UUID_JPG)))
                .doesNotThrowAnyException();
    }

    @Test
    void 발급_형식이_아닌_URL은_거절한다() {
        List<String> invalidUrls = List.of(
                PREFIX + "../banners-images/" + UUID_PNG,
                PREFIX + "0f8fad5b-d9cb-469f-a165-70867728950e.gif",
                PREFIX + "image.png",
                "https://other.example.com/notice-images/" + UUID_PNG,
                PREFIX);

        for (String url : invalidUrls) {
            assertThatThrownBy(() -> noticeImageStorage.validate(List.of(url)))
                    .as(url)
                    .isInstanceOf(NoticeException.class);
        }
    }

    @Test
    void 같은_URL을_두_번_넣으면_거절한다() {
        assertThatThrownBy(() -> noticeImageStorage.validate(List.of(PREFIX + UUID_PNG, PREFIX + UUID_PNG)))
                .isInstanceOf(NoticeException.class);
    }

    @Test
    void 업로드_URL은_notice_images_아래_UUID_이름으로_발급한다() {
        given(s3Service.createPreSignedUrlForPutObject(eq(BUCKET), anyString(), eq("image/png"))).willReturn("signed");
        given(s3Service.getUrl(eq(BUCKET), org.mockito.ArgumentMatchers.startsWith("notice-images/")))
                .willAnswer(invocation -> PREFIX + ((String) invocation.getArgument(1)).substring("notice-images/".length()));

        var uploadUrl = noticeImageStorage.createUploadUrl("image/png");

        assertThat(uploadUrl.uploadUrl()).isEqualTo("signed");
        assertThatCode(() -> noticeImageStorage.validate(List.of(uploadUrl.imageUrl()))).doesNotThrowAnyException();
    }

    @Test
    void 지원하지_않는_형식은_업로드_URL을_발급하지_않는다() {
        assertThatThrownBy(() -> noticeImageStorage.createUploadUrl("image/gif")).isInstanceOf(NoticeException.class);
    }

}
