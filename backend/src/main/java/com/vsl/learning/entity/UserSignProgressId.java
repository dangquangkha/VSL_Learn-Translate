package com.vsl.learning.entity;

import java.io.Serializable;
import java.util.Objects;

// Khoá tổ hợp (user_id, sign_id) cho user_sign_progress (spec §5.3). Tên trường PHẢI khớp
// hệt tên trường @Id trên UserSignProgress — yêu cầu của @IdClass.
public class UserSignProgressId implements Serializable {

    private Long userId;
    private Long signId;

    public UserSignProgressId() {
    }

    public UserSignProgressId(Long userId, Long signId) {
        this.userId = userId;
        this.signId = signId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserSignProgressId that)) return false;
        return Objects.equals(userId, that.userId) && Objects.equals(signId, that.signId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, signId);
    }
}
