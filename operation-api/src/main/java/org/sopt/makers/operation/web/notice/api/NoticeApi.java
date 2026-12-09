package org.sopt.makers.operation.web.notice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import java.security.Principal;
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
            description = """
                    sendType이 INSTANT면 즉시 발송, RESERVED면 postDate·postTime에 예약 발송한다. 응답 id는 공지 ID다.
                    제목은 20자까지. 코드포인트로 센다(😀는 1자, 👨‍👩‍👧처럼 합쳐진 이모지는 여러 자. JS의 [...str].length와 같다).
                    예약 시각은 08:00부터 20:59까지만 받는다(즉시 발송은 제한 없음).""",
            responses = {
                    @ApiResponse(responseCode = "201", description = "공지 즉시 발송 성공 / 공지 예약 발송 성공"),
                    @ApiResponse(responseCode = "400", description = "제목 길이·이미지·링크·발송 일시(예약 가능 시간 포함)가 올바르지 않거나 발송에 실패했습니다."),
                    @ApiResponse(responseCode = "500", description = "서버 내부 오류")
            }
    )
    ResponseEntity<BaseResponse<?>> createNotice(@Parameter(hidden = true) Principal principal, NoticeCreateRequest request);

    @Operation(
            summary = "공지 리스트 조회 API",
            description = "삭제된 공지는 빠진다. status: SCHEDULED(발송 예약), COMPLETED(발송 완료). 비우면 전체. 예약 시각이 지난 예약은 COMPLETED로 분류한다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 리스트 조회 성공")
            }
    )
    ResponseEntity<BaseResponse<?>> getNotices(Integer generation, AlarmStatus status, Pageable pageable);

    @Operation(
            summary = "공지 발송 대상 인원 조회 API",
            description = """
                    작성 전 대상 인원을 보여주기 위한 API. 활동 회원(ACTIVE)은 현재 기수의 파트 인원을 센다(part를 비우면 전체 파트).
                    전체 발송(ALL)은 서버가 수신자 수를 정할 수 없어 targetCount가 null이다. CSV는 첨부한 목록의 크기를 쓴다(400).""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 발송 대상 인원 조회 성공"),
                    @ApiResponse(responseCode = "400", description = "CSV 대상은 인원을 조회하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> getTargetCount(AlarmTargetType targetType, AlarmTargetPart part);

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
                    발송 전: 본문·이미지·링크·푸시 문구·발송 일시를 바꾸고 예약을 다시 잡는다. 일시를 바꾸면 08:00~20:59만 받는다.
                    발송 후: 본문·이미지·링크만 바꾼다. 발송 일시(postDate·postTime)를 보내면 값과 관계없이 400(NOTICE_ALREADY_SENT).
                    제목은 바꿀 때만 20자 제한을 본다.
                    내용과 일시가 모두 기존과 같으면 아무것도 바꾸지 않는다(수정 시각·수정자 그대로, "수정됨"이 되지 않음).
                    발송 1분 전부터는 수정할 수 없다(400). 예약 시각이 지나면 발송 후로 본다.
                    imageUrls는 최종 목록이다. 빠진 이미지의 S3 파일은 지우지 않는다.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공지 수정 성공"),
                    @ApiResponse(responseCode = "400", description = "이미 발송된 공지에 일시 포함, 발송 1분 전 수정, 1분 안쪽 예약, 예약 가능 시간 밖, 제목 20자 초과"),
                    @ApiResponse(responseCode = "404", description = "공지가 존재하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> updateNotice(
            @Parameter(hidden = true) Principal principal, long noticeId, NoticeUpdateRequest request);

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

    @Operation(
            summary = "공지 리마인드 발송 API",
            description = """
                    발송된 공지를 첫 발송과 같은 대상에게 즉시 다시 보낸다. 푸시 제목은 "[리마인드] " + 현재 공지 제목,
                    본문·링크는 현재 공지 내용이다. 발송 시각 제한은 없다. 공지 내용(updatedAt)은 바뀌지 않는다.""",
            responses = {
                    @ApiResponse(responseCode = "201", description = "공지 리마인드 발송 성공"),
                    @ApiResponse(responseCode = "400", description = "발송되지 않은(발송 전·실패) 공지이거나 발송에 실패했습니다."),
                    @ApiResponse(responseCode = "404", description = "공지가 존재하지 않습니다.")
            }
    )
    ResponseEntity<BaseResponse<?>> sendReminder(long noticeId);
}
