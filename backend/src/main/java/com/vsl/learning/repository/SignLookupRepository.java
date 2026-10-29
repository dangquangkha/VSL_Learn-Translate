package com.vsl.learning.repository;

import com.vsl.vocabulary.entity.Sign;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Repository chỉ-đọc của module learning lên bảng `signs`, dùng để tra `code` -> id
// nội bộ khi ghi lượt luyện. Learning không bao giờ ghi vào bảng này.
//
// Trước đây module này có entity `Sign` riêng để không phụ thuộc vào com.vsl.vocabulary
// khi hai module được dựng song song. Hai entity cùng tên trên cùng một bảng khiến
// Spring context không nạp nổi ("entity names must be distinct"), nên nay dùng chung
// com.vsl.vocabulary.entity.Sign — một entity cho một bảng.
public interface SignLookupRepository extends JpaRepository<Sign, Long> {
    Optional<Sign> findByCode(String code);
}
