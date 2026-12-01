package org.sopt.makers.operation.notice.repository;

import java.util.Optional;
import org.sopt.makers.operation.notice.domain.Notice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoticeRepository extends JpaRepository<Notice, Long>, NoticeCustomRepository {

    Optional<Notice> findByIdAndDeletedAtIsNull(Long id);
}
