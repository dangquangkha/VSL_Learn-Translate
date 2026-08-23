package com.vsl.learning.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Chiếu tối thiểu, CHỈ ĐỌC lên bảng `signs` (spec §5.1) để module learning tự tra `code` ->
// id nội bộ khi ghi lượt luyện, mà không phụ thuộc vào com.vsl.vocabulary (module đó do một
// agent khác dựng song song — xem plan Task 6/7). Learning không bao giờ ghi vào bảng này.
@Entity
@Table(name = "signs")
public class Sign {

    @Id
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;

    protected Sign() {
    }

    /** Dựng thủ công cho test — ánh xạ JPA thật luôn đi qua constructor rỗng ở trên. */
    public static Sign of(Long id, String code) {
        Sign sign = new Sign();
        sign.id = id;
        sign.code = code;
        return sign;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }
}
