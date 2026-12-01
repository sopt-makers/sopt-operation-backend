package org.sopt.makers.operation.web.notice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.dto.BaseResponse;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeImageUploadUrlRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

@Tag(name = "공식 공지", description = "임원진 공지 작성·발송·수정·삭제 (어드민)")
public interface NoticeApi {

    @Operation(
            summary = "공지 이미지 업로드 URL 발급 API",
            description = "최대 6장. 응답의 uploadUrl로 PUT 업로드하고(Content-Type 헤더 필수), imageUrl을 공지 작성·수정에 쓴다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 이미지 업로드 URL 발급 성공"),
                    @ApiResponse(responseCode = "400", description = "지원하지 않는 이미지 형식입니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> createImageUploadUrls(NoticeImageUploadUrlRequest request);

    @Operation(
            summary = "공지 작성·발송 API",
            description = "sendType이 INSTANT면 즉시 발송, RESERVED면 postDate·postTime에 예약 발송한다. 응답 id는 공지 ID다.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "공지 즉시 발송 성공 / 공지 예약 발송 성공"),
                    @ApiResponse(responseCode = "400", description = "이미지·링크·발송 일시가 올바르지 않거나 발송에 실패했습니다."),
                    @ApiResponse(responseCode = "500", description = "서버 내부 오류")
            }
    )
    ResponseEntity<BaseResponse<?>> createNotice(NoticeCreateRequest request);

    @Operation(
            summary = "공지 리스트 조회 API",
            description = "삭제된 공지는 빠진다. status: SCHEDULED(발송 예약), COMPLETED(발송 완료). 비우면 전체. 예약 시각이 지난 예약은 COMPLETED로 분류한다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 리스트 조회 성공")
            }
    )
    ResponseEntity<BaseResponse<?>> getNotices(Integer generation, AlarmStatus status, Pageable pageable);

    @Operation(
            summary = "공지 상세 조회 API",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 상세 조회 성공"),
                    @ApiResponse(responseCode = "404", description = "공지가 존재하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> getNotice(long noticeId);

    @Operation(
            summary = "공지 수정 API",
            description = """
                    발송 대상은 바꿀 수 없다.
                    발송 전: 본문·이미지·링크·푸시 문구·발송 일시를 바꾸고 예약을 다시 잡는다.
                    발송 후: 본문·이미지·링크만 바꾼다. 발송 일시를 보내면 400.
                    발송 1분 전부터는 수정할 수 없다(400). 예약 시각이 지나면 발송 후로 본다.
                    imageUrls는 최종 목록이다. 빠진 이미지의 S3 파일은 지우지 않는다.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 수정 성공"),
                    @ApiResponse(responseCode = "400", description = "이미 발송된 공지의 일시 변경, 발송 1분 전 수정, 1분 안쪽 예약"),
                    @ApiResponse(responseCode = "404", description = "공지가 존재하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> updateNotice(long noticeId, NoticeUpdateRequest request);

    @Operation(
            summary = "공지 삭제 API",
            description = "공지는 소프트 삭제한다. 발송 전이면 예약을 취소하고 발송 정보(alarms 행)는 물리 삭제한다(나간 기록이 없으므로). 발송 후면 발송 정보를 이력으로 남긴다. 발송 1분 전부터는 삭제할 수 없다. 앱에서는 볼 수 없는 공지(404)가 된다. 이미지 S3 파일은 지우지 않는다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 삭제 성공"),
                    @ApiResponse(responseCode = "400", description = "발송 1분 전부터는 수정하거나 삭제할 수 없습니다."),
                    @ApiResponse(responseCode = "404", description = "공지가 존재하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> deleteNotice(long noticeId);
}
