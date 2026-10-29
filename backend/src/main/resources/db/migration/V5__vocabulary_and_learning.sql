-- V5__vocabulary_and_learning.sql
-- Spec 008 §5.1-5.3 — chế độ Học: danh mục ký hiệu, lượt luyện tập, tiến độ Leitner.

-- ---------------------------------------------------------------------------
-- signs — danh mục ký hiệu đem dạy.
-- Chỉ seed nhãn có dictionary_source = QIPEDC (đã đối chiếu từ điển thật).
-- Nhãn UNVERIFIED trong shared/labels.json KHÔNG đem dạy.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS signs (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    -- khớp id trong shared/labels.json; dùng để tra xác suất trong vector 51 lớp
    label_index INT NOT NULL UNIQUE,
    display_name_vi VARCHAR(255) NOT NULL,
    topic VARCHAR(64) NOT NULL,
    -- Để NULL cho tới khi người thạo VSL xác minh. KHÔNG sinh mô tả bằng máy:
    -- dạy sai ở chế độ Học thì người học mang cái sai đi giao tiếp với người
    -- khiếm thính thật và không có cách nào biết (SRS §L-4).
    description_vi TEXT,
    -- Đường dẫn tĩnh tới clip .vslm mẫu; NULL nếu ký hiệu chưa được quay.
    reference_clip_path VARCHAR(255),
    dictionary_source VARCHAR(32) NOT NULL,
    display_order INT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_signs_topic ON signs(topic, display_order);

-- ---------------------------------------------------------------------------
-- practice_attempts — mỗi lần người học luyện một ký hiệu.
--
-- score do CLIENT tính và gửi lên: NFR-S03 cấm landmark rời khỏi máy người
-- dùng nên backend không có dữ liệu để tự chấm. Backend chặn miền giá trị và
-- tự tính verdict, nhưng KHÔNG xác minh được điểm. Hạn chế L-008-1.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS practice_attempts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sign_id BIGINT NOT NULL REFERENCES signs(id) ON DELETE CASCADE,
    score SMALLINT NOT NULL CHECK (score BETWEEN 0 AND 100),
    -- PASS >= 70 · NEAR 40..69 · FAIL < 40. Backend tự tính, không nhận từ client.
    verdict VARCHAR(16) NOT NULL CHECK (verdict IN ('PASS', 'NEAR', 'FAIL')),
    predicted_label VARCHAR(64) NOT NULL,
    confidence REAL NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_attempts_user_time ON practice_attempts(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_attempts_user_sign ON practice_attempts(user_id, sign_id);

-- ---------------------------------------------------------------------------
-- user_sign_progress — trạng thái Leitner của một người học với một ký hiệu.
-- Giãn cách theo bậc (ngày): 1→0, 2→1, 3→3, 4→7, 5→14.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_sign_progress (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sign_id BIGINT NOT NULL REFERENCES signs(id) ON DELETE CASCADE,
    leitner_box SMALLINT NOT NULL DEFAULT 1 CHECK (leitner_box BETWEEN 1 AND 5),
    due_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_score SMALLINT NOT NULL CHECK (last_score BETWEEN 0 AND 100),
    total_attempts INT NOT NULL DEFAULT 0,
    passed_attempts INT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, sign_id)
);

CREATE INDEX IF NOT EXISTS idx_progress_user_due ON user_sign_progress(user_id, due_at);

-- ---------------------------------------------------------------------------
-- Seed 10 ký hiệu QIPEDC.
--
-- reference_clip_path NULL cho them, buc_minh, nuoc_viet_nam, nguoi_nuoc_ngoai
-- vì bốn ký hiệu này chưa có clip nào trong đợt quay 1 — cần mốc m2 (L-008-3).
-- description_vi để NULL toàn bộ — xem ghi chú ở bảng signs.
-- ---------------------------------------------------------------------------
INSERT INTO signs (code, label_index, display_name_vi, topic, description_vi,
                   reference_clip_path, dictionary_source, display_order)
VALUES
    ('chao',             1,  'Chào',              'Chào hỏi',              NULL, '/reference/chao.vslm',     'QIPEDC', 1),
    ('xin_loi',          3,  'Xin lỗi',           'Chào hỏi',              NULL, '/reference/xin_loi.vslm',  'QIPEDC', 2),
    ('tam_biet',         4,  'Tạm biệt',          'Chào hỏi',              NULL, '/reference/tam_biet.vslm', 'QIPEDC', 3),
    ('bo',               22, 'Bố',                'Gia đình',              NULL, '/reference/bo.vslm',       'QIPEDC', 1),
    ('me',               23, 'Mẹ (má)',           'Gia đình',              NULL, '/reference/me.vslm',       'QIPEDC', 2),
    ('them',             42, 'Thèm',              'Cảm xúc',               NULL, NULL,                       'QIPEDC', 1),
    ('buc_minh',         44, 'Bực mình',          'Cảm xúc',               NULL, NULL,                       'QIPEDC', 2),
    ('mu_chu',           43, 'Mù chữ',            'Con người & nơi chốn',  NULL, '/reference/mu_chu.vslm',   'QIPEDC', 1),
    ('nuoc_viet_nam',    45, 'Nước Việt Nam',     'Con người & nơi chốn',  NULL, NULL,                       'QIPEDC', 2),
    ('nguoi_nuoc_ngoai', 46, 'Người nước ngoài',  'Con người & nơi chốn',  NULL, NULL,                       'QIPEDC', 3);
