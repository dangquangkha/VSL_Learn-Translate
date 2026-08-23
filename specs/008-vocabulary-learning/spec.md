# Feature Specification: Chế độ Học — Vocabulary & Learning

**Feature Branch**: `008-vocabulary-learning`
**Created**: 2026-08-23
**Status**: Draft
**Owner**: P1 (Tài) — chuyển từ P4 (Hùng)
**Tasks**: P4-1 … P4-6
**Input**: Chuyển toàn bộ lane P4 sang Tài; dựng trọn chế độ Học từ 0/6 task.

---

## 1. Context

### 1.1 Problem Statement

Chế độ Học là một trong hai chế độ sản phẩm (cùng chế độ Dịch) và hiện **chưa có gì**: `frontend/src/pages/LearnPage.tsx` là stub, backend chưa có bảng `signs`, `practice_attempts`, `user_sign_progress`. Sáu task P4-1…P4-6 đều `todo`.

Toàn bộ hạ tầng phụ thuộc đã sẵn sàng: FE shell (P2-1), `useVslWorker` + ONNX giả (P1-2, P2-2), module landmark dùng chung `shared/landmarks/` (P1-4), `auth` với vai trò `LEARNER` (P2-1), `GET /api/model/active` (P5-1). Việc còn lại là dựng hai module backend và bốn màn frontend.

### 1.2 Business Value

Không có chế độ Học thì sản phẩm chỉ còn một nửa: người dùng dịch được ký hiệu người khác làm nhưng không học được cách tự làm. FR-B02…B05 đều là P0 trong SRS §3.

### 1.3 Success Metrics

| Chỉ số | Ngưỡng |
|---|---|
| Người học mở `/learn` thấy đủ 10 ký hiệu nhóm theo chủ đề | 100% |
| Một lượt luyện tập từ đếm ngược đến khi thấy điểm | < 8 giây |
| Điểm và bậc Leitner được ghi bền, đọc lại đúng sau khi đăng nhập lại | 100% |
| Landmark hoặc video rời khỏi máy người dùng | **0 byte** (NFR-S03) |

### 1.4 Scope Boundary

**Trong phạm vi:** FR-B02, FR-B03, FR-B04, FR-B05 và logic Leitner.

**Ngoài phạm vi:** FR-B06 (lộ trình mở khoá dần), FR-B07 (phản hồi DTW), FR-B08 (cụm giao tiếp).

---

## 2. Actors

| Actor | Vai trò trong tính năng |
|---|---|
| **LEARNER** | Xem danh sách ký hiệu, xem chi tiết, luyện tập, xem tiến độ của chính mình |
| **Khách chưa đăng nhập** | Chỉ xem được danh sách và chi tiết ký hiệu; không luyện tập, không có tiến độ |
| **ADMIN** | Không có màn riêng ở tính năng này; quản lý từ vựng đã thuộc P5 (`AdminVocabularyController`) |

### Out-of-scope Actors

**CONTRIBUTOR** — người quay dữ liệu, thuộc chế độ Recorder (P3). Không đụng tới ở đây.

---

## 3. Functional Requirements

### 3.0 Điều kiện tiên quyết về hạ tầng

Sáu hạng mục dưới đây **chưa tồn tại** trong repo và mọi phần còn lại của spec phụ thuộc vào chúng. Chúng được nêu thành FR vì đây là công việc thật, không phải giả định.

- **FR-008-P01** — Hệ thống PHẢI có duy nhất một migration cho mỗi số version. Hiện có hai file cùng version 3 (`V3__init_collection_schema.sql` từ PR #6 và `V3__model_versions_and_processing_jobs.sql` từ PR #13); Flyway từ chối khởi động khi gặp trùng. File thứ hai PHẢI được đổi thành `V4__model_versions_and_processing_jobs.sql`.
- **FR-008-P02** — Hệ thống PHẢI có một test để Flyway **phân giải** toàn bộ migration, đủ bắt trùng số version và version đánh lùi. `ApplicationContextTest` hiện đặt `spring.flyway.enabled=false` nên không bắt được.

  > **Không thi hành được toàn bộ migration trong test.** `V2__seed_admin_user.sql` dùng `ON CONFLICT ... DO NOTHING` — cú pháp riêng của Postgres mà H2 kể cả ở `MODE=PostgreSQL` cũng từ chối (SQL state 42000). Đã thử và xác nhận bằng lần chạy thật. Vì vậy test dừng ở mức `flyway.info()`: đủ kích hoạt `checkForIncompatibilities()` nhưng không chạy SQL. Muốn phủ cả đường thi hành thì cần Postgres thật qua Testcontainers — nằm ngoài phạm vi spec này, ghi lại thành Q-008-3.
- **FR-008-P03** — `frontend` PHẢI resolve được alias `@shared` trỏ tới `shared/` trong cả `vite.config.ts`, `tsconfig.json` (kèm mở rộng `include`) và `vitest.config.ts`. Hiện chỉ `tools/recorder-lite` có alias này.
- **FR-008-P04** — `frontend` PHẢI khai báo phụ thuộc `@mediapipe/tasks-vision` cùng phiên bản với `tools/recorder-lite` (`1.0.1`). `shared/landmarks/mediapipe.ts` cố ý không import runtime, app dùng phải tự cung cấp.
- **FR-008-P05** — `shared/landmarks/` PHẢI có hàm đọc file `.vslm` trả về `FrameSample[]`. Hiện chỉ có `vslmWriter.ts` (đường ghi). Định dạng nhị phân: `[uint32 LE headerLen][header JSON UTF-8][Float32 LE landmarks][Float32 LE timestamps][uint8 mask x3]`.
- **FR-008-P06** — `playSkeleton()` PHẢI nhận tuỳ chọn tốc độ phát để phục vụ nút tua chậm 0,5×. Hiện chỉ phát đúng thời gian thực.
- **FR-008-P07** — Web Worker suy luận PHẢI dùng đúng hợp đồng ONNX 3 tensor mà `ai_pipeline` đang export. Hiện `frontend/src/workers/vslWorker.ts` dựng **một** tensor `[1, 32, 55, 3]` tên `input` và đọc output tên `output`; hợp đồng thật là:

  | Tensor | Kiểu | Shape |
  |---|---|---|
  | `landmarks` | float32 | `[1, 60, 75, 4]` |
  | `mask` | float32 | `[1, 60, 3]` |
  | `timestamps` | float32 | `[1, 60]` |
  | `logits` (output) | float32 | `[1, 51]` |

  Sai cả ba trục: 32 vs 60 khung, 55 vs 75 điểm, 3 vs 4 giá trị/điểm. Nguồn sự thật: `ai_pipeline/models/vsl_classifier_v2.py` (`NUM_FRAMES_IN=60`, `NUM_POINTS_RAW=75`, `VALUES_PER_POINT=4`, `NUM_MASK_CH=3`) và `ai_pipeline/export/export_onnx.py:130`. `useSlidingWindow.WINDOW_SIZE` PHẢI đổi 32 → 60. `frontend/public/models/README.md` PHẢI được sửa theo (đang ghi hợp đồng 1 tensor đã bị loại bỏ).

- **FR-008-P08** — `frontend/public/models/` PHẢI có file ONNX giả để nạp được. Hiện thư mục chỉ có README, chưa từng có file `.onnx` nào, nên đường suy luận phía client chưa chạy thật lần nào.

  > **Ghi chú phạm vi:** P07 và P08 nằm trong lane P2 (Khải), không phải P4. Được gộp vào spec này vì chế độ Học không thể chấm điểm nếu thiếu, và vì chế độ Dịch đang vướng đúng lỗi đó. Phải báo Khải khi PR mở.

### 3.1 Danh sách từ vựng (FR-B02)

- **FR-008-01** — Khi người dùng mở `/learn`, hệ thống PHẢI hiển thị 10 ký hiệu có `dictionary_source = QIPEDC`, nhóm theo chủ đề.
- **FR-008-02** — Hệ thống PHẢI nhóm 10 ký hiệu thành 4 chủ đề: *Chào hỏi* (`chao`, `xin_loi`, `tam_biet`), *Gia đình* (`bo`, `me`), *Cảm xúc* (`them`, `buc_minh`), *Con người & nơi chốn* (`nuoc_viet_nam`, `nguoi_nuoc_ngoai`, `mu_chu`).
- **FR-008-03** — Khi người dùng đã đăng nhập, mỗi ký hiệu PHẢI hiện trạng thái tiến độ: *Chưa học* · *Bậc N/5* · *Tới hạn ôn*.
- **FR-008-04** — Khi người dùng chưa đăng nhập, danh sách vẫn PHẢI hiển thị đầy đủ nhưng không kèm trạng thái tiến độ.

### 3.2 Chi tiết ký hiệu (FR-B03)

- **FR-008-05** — Khi người dùng mở `/learn/{code}`, hệ thống PHẢI phát lặp vô hạn khung xương của clip mẫu tương ứng lên `<canvas>`.
- **FR-008-06** — Hệ thống PHẢI cung cấp nút chuyển giữa tốc độ 1× và 0,5×.
- **FR-008-07** — Hệ thống PHẢI hiển thị nguồn tra cứu (`dictionary_source`) kèm liên kết tới `qipedc.moet.gov.vn`.
- **FR-008-08** — Khi ký hiệu **chưa có** clip mẫu, hệ thống PHẢI hiển thị thông báo "Chưa có video mẫu" kèm liên kết từ điển, KHÔNG hiển thị canvas rỗng.
- **FR-008-09** — Khi `description_vi` rỗng, hệ thống PHẢI hiển thị "Chưa có mô tả được người thạo VSL xác minh". Hệ thống KHÔNG ĐƯỢC hiển thị mô tả do máy sinh ra.

### 3.3 Luyện tập (FR-B04)

- **FR-008-10** — Khi người học bấm "Bắt đầu luyện", hệ thống PHẢI đếm ngược 3 giây trước khi ghi.
- **FR-008-11** — Hệ thống PHẢI ghi landmark trong đúng 3 giây, hiển thị chỉ báo đang ghi.
- **FR-008-12** — Kết thúc ghi, hệ thống PHẢI chạy suy luận **một lần** trên cửa sổ 60 khung vừa ghi và lấy xác suất mà model gán cho **nhãn đang luyện** (không phải nhãn top-1), tra theo `labelIndex` của ký hiệu.

  > **Trạng thái sau khi FR-008-P07 đã làm xong.** Model trả logit thô (`vsl_classifier_v2.py` kết thúc bằng `return logits`, không có softmax trong graph). Worker áp softmax **đúng một lần** rồi gửi ra trường `probs` của `WorkerOutMessage`, và `useVslWorker` đã expose `probs: Float32Array | null`. Nơi tiêu thụ chỉ việc đọc `probs[labelIndex]` — KHÔNG áp softmax lần nữa.
  >
  > *(Bản đầu của spec ghi trường này tên `logits` và nói nó "chứa xác suất". Đúng với mã cũ, nhưng gây hiểu nhầm; FR-008-P07 đã đổi tên thành `probs` cho khớp nội dung.)*
- **FR-008-13** — Điểm PHẢI bằng xác suất của nhãn đúng nhân 100, làm tròn về số nguyên.
- **FR-008-14** — Hệ thống PHẢI phân loại: **≥ 70 Đạt** · **40–69 Gần đúng** · **< 40 Chưa đúng**.
- **FR-008-15** — Khi nhãn top-1 là `idle`, hệ thống PHẢI hiển thị "Chưa phát hiện được ký hiệu nào" thay cho điểm 0, và KHÔNG ghi lượt này về backend.
- **FR-008-16** — Sau khi chấm, hệ thống PHẢI gửi `POST /api/practice/attempts` gồm `signCode`, `score`, `predictedLabel`, `confidence`.
- **FR-008-17** — Hệ thống PHẢI hiển thị thường trực dòng chữ theo SRS §L-7: *"Ứng dụng dạy ký hiệu ở dạng từ điển. Để giao tiếp tự nhiên, hãy học thêm trực tiếp từ người khiếm thính hoặc giáo viên VSL."*

### 3.4 Leitner & tiến độ (FR-B05)

- **FR-008-18** — Hệ thống PHẢI duy trì bậc Leitner 1…5 cho mỗi cặp (người học, ký hiệu).
- **FR-008-19** — Khi verdict là **Đạt**, bậc PHẢI tăng 1 (tối đa 5). Khi **Chưa đúng**, bậc PHẢI về 1. Khi **Gần đúng**, bậc PHẢI giữ nguyên.
- **FR-008-20** — Hệ thống PHẢI đặt hạn ôn tập theo bậc: bậc 1 → 0 ngày, bậc 2 → 1 ngày, bậc 3 → 3 ngày, bậc 4 → 7 ngày, bậc 5 → 14 ngày, tính từ thời điểm luyện.
- **FR-008-21** — Khi người học mở `/learn/progress`, hệ thống PHẢI hiển thị lịch sử điểm theo thời gian, chuỗi ngày luyện liên tiếp, và danh sách ký hiệu tới hạn ôn.
- **FR-008-22** — Chuỗi ngày liên tiếp PHẢI tính theo ngày lịch múi giờ `Asia/Ho_Chi_Minh`, theo đúng quy tắc sau, không diễn giải khác:
  - Đếm lùi các ngày lịch liên tiếp có ít nhất một lượt luyện.
  - Điểm bắt đầu là **hôm nay** nếu hôm nay đã có lượt; ngược lại là **hôm qua**.
  - Nếu cả hôm nay lẫn hôm qua đều không có lượt nào → `streakDays = 0`.
  - Một ngày có nhiều lượt vẫn chỉ tính là một ngày.

### 3.5 Nguồn model (P4-6)

- **FR-008-23** — Hệ thống PHẢI lấy URL model từ `GET /api/model/active` thay vì hằng số cứng. Khi mốc m3 hoàn tất, đổi bản active là đủ, không sửa mã nguồn.
- **FR-008-24** — Khi `GET /api/model/active` lỗi hoặc chưa có bản active, màn luyện tập PHẢI báo "Chưa có model khả dụng" và vô hiệu hoá nút luyện, KHÔNG im lặng rơi về model cứng.

### 3.6 Xử lý lỗi & hành vi không mong muốn

- **FR-008-25** — Khi người dùng từ chối quyền webcam, hệ thống PHẢI hiển thị hướng dẫn bật lại quyền và KHÔNG treo ở màn đếm ngược.
- **FR-008-26** — Khi trong 3 giây ghi không có khung nào thấy tay, hệ thống PHẢI báo "Không thấy tay trong khung hình" và KHÔNG gửi lượt về backend.
- **FR-008-27** — Khi `POST /api/practice/attempts` thất bại, hệ thống PHẢI vẫn hiển thị điểm cho người học và báo rõ "Chưa lưu được tiến độ".
- **FR-008-28** — Backend PHẢI từ chối `score` ngoài khoảng 0…100 bằng HTTP 400 theo khuôn `ApiErrorResponse`.

  > **Đính chính.** Bản đầu của spec này ghi khuôn lỗi là `com.vsl.auth.dto.ErrorResponse`. Sai. `GlobalExceptionHandler` trả `com.vsl.common.api.ApiErrorResponse` (`{code, message, correlationId, details}`) ở mọi nhánh, và các module collection / modelregistry / quality đều ném `ApiException`. Module mới phải theo `ApiException` cho nhất quán.
- **FR-008-29** — Backend PHẢI lấy danh tính người học từ JWT. Nếu request body chứa `userId`, backend PHẢI bỏ qua trường đó.
- **FR-008-30** — Backend PHẢI trả 404 khi `signCode` không tồn tại (ném `ApiException`, xem đính chính ở FR-008-28), và KHÔNG tự tạo bản ghi ký hiệu mới.
- **FR-008-31** — Backend PHẢI tự tính lại verdict từ `score` theo ngưỡng ở FR-008-14, KHÔNG tin verdict do client gửi.
- **FR-008-32** — Khi người dùng chưa đăng nhập gọi `/api/practice/*`, hệ thống PHẢI trả 401 theo `RestAuthenticationEntryPoint` sẵn có.

---

## 4. Non-Functional Requirements

| Mã | Yêu cầu |
|---|---|
| **NFR-008-01** | Landmark và khung hình webcam KHÔNG BAO GIỜ rời khỏi máy người dùng. Chỉ điểm số và mã nhãn được gửi đi (SRS NFR-S03). |
| **NFR-008-02** | Suy luận một cửa sổ 3 giây PHẢI xong dưới 500ms trên máy tham chiếu để tổng một lượt < 8s. |
| **NFR-008-03** | Clip mẫu PHẢI phục vụ từ tài nguyên tĩnh của ứng dụng, chạy được khi mất mạng. |
| **NFR-008-04** | Mã mới PHẢI có unit/integration test đi kèm (AGENTS.md §4). |
| **NFR-008-05** | Ngưỡng điểm và giãn cách Leitner khai báo một chỗ duy nhất ở mỗi phía (một hằng số backend, một hằng số frontend), khớp §5.5. |

---

## 5. Data Model & Interface Contracts

### 5.1 Bảng `signs`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL PK | |
| `code` | VARCHAR(64) UNIQUE NOT NULL | khớp `labels.json.code` |
| `label_index` | INTEGER UNIQUE NOT NULL | khớp `labels.json.id`, dùng để tra xác suất trong vector 51 lớp |
| `display_name_vi` | VARCHAR(255) NOT NULL | |
| `topic` | VARCHAR(64) NOT NULL | một trong 4 chủ đề FR-008-02 |
| `description_vi` | TEXT NULL | **để NULL** cho tới khi người thạo VSL xác minh |
| `reference_clip_path` | VARCHAR(255) NULL | đường dẫn tĩnh tới `.vslm` mẫu, NULL nếu chưa có |
| `dictionary_source` | VARCHAR(32) NOT NULL | `QIPEDC` |
| `display_order` | INTEGER NOT NULL | thứ tự trong chủ đề |

### 5.2 Bảng `practice_attempts`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL PK | |
| `user_id` | BIGINT NOT NULL FK → `users(id)` | lấy từ JWT |
| `sign_id` | BIGINT NOT NULL FK → `signs(id)` | |
| `score` | SMALLINT NOT NULL | 0…100, ràng buộc CHECK |
| `verdict` | VARCHAR(16) NOT NULL | `PASS` / `NEAR` / `FAIL`, backend tự tính |
| `predicted_label` | VARCHAR(64) NOT NULL | nhãn top-1 client báo, để đối chiếu |
| `confidence` | REAL NOT NULL | xác suất top-1 |
| `created_at` | TIMESTAMPTZ NOT NULL DEFAULT now() | |

Index: `(user_id, created_at DESC)`, `(user_id, sign_id)`.

### 5.3 Bảng `user_sign_progress`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `user_id` | BIGINT NOT NULL FK | PK tổ hợp với `sign_id` |
| `sign_id` | BIGINT NOT NULL FK | |
| `leitner_box` | SMALLINT NOT NULL DEFAULT 1 | 1…5, CHECK |
| `due_at` | TIMESTAMPTZ NOT NULL | |
| `last_score` | SMALLINT NOT NULL | |
| `total_attempts` | INTEGER NOT NULL DEFAULT 0 | |
| `passed_attempts` | INTEGER NOT NULL DEFAULT 0 | |
| `updated_at` | TIMESTAMPTZ NOT NULL | |

### 5.4 API Contracts

`GET /api/signs` và `GET /api/signs/{code}` **KHÔNG BAO GIỜ** trả tiến độ người học — chúng công khai và không đọc JWT. Badge tiến độ ở FR-008-03 do frontend ghép từ `GET /api/practice/progress`. Không thêm trường tiến độ vào hai endpoint này.

**`GET /api/signs`** — công khai.

```json
{ "topics": [ { "topic": "Chào hỏi",
  "signs": [ { "code": "chao", "labelIndex": 1, "displayNameVi": "Chào",
               "hasReferenceClip": true, "dictionarySource": "QIPEDC" } ] } ] }
```

**`GET /api/signs/{code}`** — công khai.

```json
{ "code": "chao", "labelIndex": 1, "displayNameVi": "Chào", "topic": "Chào hỏi",
  "descriptionVi": null, "referenceClipPath": "/reference/chao.vslm",
  "dictionarySource": "QIPEDC" }
```

404 khi không tồn tại.

**`POST /api/practice/attempts`** — cần JWT, vai trò `LEARNER`.

```json
// request
{ "signCode": "chao", "score": 82, "predictedLabel": "chao", "confidence": 0.82 }
// response 201
{ "score": 82, "verdict": "PASS", "leitnerBox": 3, "dueAt": "2026-08-26T10:00:00Z" }
```

Trường `userId` trong body bị bỏ qua (FR-008-29). `score` ngoài 0…100 → 400.

**`GET /api/practice/progress`** — cần JWT.

```json
{ "streakDays": 4,
  "perSign": [ { "code": "chao", "leitnerBox": 3, "dueAt": "...", "lastScore": 82,
                 "totalAttempts": 7, "passedAttempts": 5, "isDue": false } ],
  "recentAttempts": [ { "code": "chao", "score": 82, "verdict": "PASS", "createdAt": "..." } ] }
```

### 5.5 Ngưỡng chấm điểm — nguồn sự thật duy nhất

| Verdict | Điều kiện | Tác động lên bậc Leitner |
|---|---|---|
| `PASS` | `score >= 70` | +1, tối đa 5 |
| `NEAR` | `40 <= score <= 69` | giữ nguyên |
| `FAIL` | `score < 40` | về 1 |

Giãn cách theo bậc (ngày): `{1:0, 2:1, 3:3, 4:7, 5:14}`.

### 5.6 Clip mẫu

Sáu ký hiệu **có** clip trong `data/raw/`: `chao`, `xin_loi`, `tam_biet`, `bo`, `me`, `mu_chu`.

Bốn ký hiệu **chưa có**: `them`, `buc_minh`, `nuoc_viet_nam`, `nguoi_nuoc_ngoai` → `reference_clip_path = NULL`.

Quy tắc chọn clip đại diện: trong các clip của ký hiệu đó, chọn clip có `frame_count` gần trung vị nhất; nếu hoà, chọn clip có `recorded_at` sớm nhất. Chép vào `frontend/public/reference/{code}.vslm`.

---

## 6. Acceptance Criteria

### 6.1 Chức năng

- **AC-01** — *Given* chưa đăng nhập, *When* mở `/learn`, *Then* thấy 10 ký hiệu trong 4 chủ đề, không có badge tiến độ.
- **AC-02** — *Given* đã đăng nhập và `chao` đang ở bậc 3, *When* mở `/learn`, *Then* thẻ `chao` hiện "Bậc 3/5".
- **AC-03** — *Given* mở `/learn/chao`, *When* trang tải xong, *Then* canvas phát lặp khung xương; bấm 0,5× thì thời lượng một vòng tăng gấp đôi.
- **AC-04** — *Given* mở `/learn/them` (chưa có clip), *Then* thấy "Chưa có video mẫu" và không có canvas.
- **AC-05** — *Given* model trả xác suất 0,82 cho `chao`, *When* luyện `chao`, *Then* điểm hiện 82 và verdict "Đạt".
- **AC-06** — *Given* nhãn top-1 là `idle`, *Then* hiện "Chưa phát hiện được ký hiệu nào" và không có request nào tới `/api/practice/attempts`.
- **AC-07** — *Given* bậc hiện tại 3 và verdict `FAIL`, *When* backend ghi nhận, *Then* bậc về 1 và `due_at` bằng thời điểm luyện.
- **AC-08** — *Given* client gửi `{"userId": 999, "signCode":"chao","score":80}`, *Then* bản ghi thuộc về người dùng trong JWT, không phải 999.
- **AC-09** — *Given* client gửi `score = 150`, *Then* HTTP 400.
- **AC-10a** — *Given* có lượt luyện ở các ngày D-2, D-1 và D (D = hôm nay), *When* mở tiến độ, *Then* `streakDays = 3`.
- **AC-10b** — *Given* có lượt ở D-3, D-2, D-1 nhưng hôm nay chưa luyện, *Then* `streakDays = 3` (bắt đầu đếm từ hôm qua).
- **AC-10c** — *Given* lượt gần nhất là D-2, *Then* `streakDays = 0`.
- **AC-10d** — *Given* hôm nay luyện 5 lượt, *Then* hôm nay chỉ đóng góp 1 vào `streakDays`.
- **AC-11** — *Given* `/api/model/active` trả 503, *When* mở màn luyện tập, *Then* nút luyện bị vô hiệu và hiện "Chưa có model khả dụng".
- **AC-12** — *Given* ghi 3 giây mà không khung nào thấy tay, *Then* báo "Không thấy tay trong khung hình", không gửi request.

### 6.2 Cổng phi chức năng

- **AC-13** — Flyway phân giải được toàn bộ migration: không có hai file trùng số version, và thứ tự thi hành tăng dần nghiêm ngặt. (Không phủ đường thi hành SQL — xem ghi chú ở FR-008-P02.)
- **AC-14** — Round-trip `buildVslmFile` → hàm đọc mới trả về `FrameSample[]` bằng đúng dữ liệu gốc (sai số float ≤ 1e-6).
- **AC-15** — `npm run build` và `npm run lint` của frontend xanh; `mvn clean test` xanh.
- **AC-16** — Không có request mạng nào chứa toạ độ landmark — kiểm bằng test trên `learningService`.
- **AC-17** — Worker nạp được file ONNX giả thật trong `frontend/public/models/` và chạy suy luận trả về vector 51 xác suất, tổng xấp xỉ 1,0 (sai số ≤ 1e-4). Đây là lần đầu đường suy luận client được chạy thật, không dùng frame giả.
- **AC-18** — Test PHẢI đỏ nếu ai đó đổi `NUM_FRAMES_IN`, `NUM_POINTS_RAW`, `VALUES_PER_POINT` hoặc `NUM_MASK_CH` ở `ai_pipeline` mà không cập nhật frontend — chốt hợp đồng ở một chỗ để lệch pha lần này không tái diễn.

---

## 7. Out of Scope

| Hạng mục | Lý do |
|---|---|
| FR-B06 lộ trình mở khoá dần | P1 trong SRS, không nằm trong 6 task P4 |
| FR-B07 phản hồi DTW | P2 trong SRS, cần mẫu chuẩn đã xác minh |
| FR-B08 cụm giao tiếp | Rủi ro cao nhất theo SRS §3, cần người thạo VSL xác nhận trật tự |
| Mô tả cách thực hiện ký hiệu | Nội dung dạy học, phải do người thạo VSL viết — xem §8 |
| Quản lý từ vựng phía admin | Đã thuộc P5, `AdminVocabularyController` |
| Thay ONNX giả bằng model thật | Chặn bởi mốc m3; spec này chỉ làm phần nối `/api/model/active` |

---

## 8. Open Questions & Assumptions

### Quyết định đã chốt

1. **Clip mẫu thay video mẫu** — phát lại khung xương từ `.vslm` đã quay thay vì quay video mới. Sạch bản quyền, chạy offline, dùng lại `playSkeleton` sẵn có.
2. **10 ký hiệu QIPEDC** — không seed 51 lớp; nhãn `UNVERIFIED` chưa đối chiếu từ điển thì không đem dạy.
3. **4 chủ đề** thay vì 7 như SRS — SRS viết 7 cho 50 ký hiệu; với 10 ký hiệu, 4 là con số trung thực.
4. **Chấm điểm ở client** — hệ quả bắt buộc của NFR-S03.
5. **Gộp việc sửa hợp đồng ONNX vào spec này** (FR-008-P07, P08) thay vì tách spec riêng, dù nó thuộc lane P2. Lý do: chế độ Học không chấm điểm được nếu thiếu, và tách ra thì 008 phải chờ thêm một vòng PR. Đánh đổi: PR của 008 sẽ đụng file của Khải, phải báo trước.
6. **Sửa trạng thái P2-2 và P2-4 trong TIENDO về `doing`** — hai task đang ghi `done` nhưng đường suy luận chưa từng chạy với model thật.

### Giả định & hạn chế đã biết

- **L-008-1 — Điểm số không xác minh được.** Vì landmark không được phép rời máy, backend chỉ ghi nhận điểm client gửi. Client sửa được điểm. Backend chặn miền giá trị và tự tính verdict, nhưng không thể phát hiện điểm bịa. Đây là hệ quả trực tiếp của yêu cầu riêng tư, PHẢI nêu trong báo cáo.
- **L-008-2 — Model hiện chỉ train 4 lớp.** Luyện 6 ký hiệu còn lại sẽ cho điểm vô nghĩa cho tới mốc m3. Giao diện không được trình bày điểm như thể đã đáng tin.
- **L-008-3 — Bốn ký hiệu chưa có clip mẫu.** `them`, `buc_minh`, `nuoc_viet_nam`, `nguoi_nuoc_ngoai` cần đợt quay 2 (mốc m2).
- **L-008-4 — Mô tả ký hiệu để trống.** Không sinh mô tả bằng máy. SRS §L-4 và §5 nêu rõ dạy sai ở chế độ Học nguy hiểm hơn nhận sai ở chế độ Dịch, vì người học mang cái sai đi giao tiếp với người khiếm thính thật và không có cách nào biết.

### Câu hỏi còn mở

- **Q-008-1** — Ai viết `description_vi` cho 10 ký hiệu, và khi nào? Chặn bởi giả định A-02 của SRS (mời được người thạo VSL).
- **Q-008-2** — Có nên khoá màn luyện tập cho các ký hiệu model chưa train, thay vì cho luyện rồi trả điểm vô nghĩa? Cần quyết trước mốc m3.
- **Q-008-3** — Có đưa Testcontainers + Postgres thật vào bộ test backend không? Hiện không test nào chạy migration thật, nên lỗi cú pháp SQL riêng của Postgres chỉ lộ ra lúc khởi động ứng dụng. Ngoài phạm vi spec 008.
