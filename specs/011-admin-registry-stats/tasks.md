# Tasks: Admin Services (Model Registry, Quality Control & Dataset Statistics)

**Feature Branch**: `011-admin-registry-stats`
**Created**: 2026-08-19
**Updated**: 2026-08-23 — Hoàn tất P5-6 transparency và admin vocabulary validation boundary
**Owner**: Đức (P5)
**Spec**: [`spec.md`](spec.md) · **Plan**: [`plan.md`](plan.md)

---

## Giai đoạn ① — Backend Foundation (P5-1 & P5-2)

> Không bị chặn bởi ai. Bắt đầu ngay.

### 1. Database Migration

- [X] **T-1.1**: Tạo `V3__model_versions_and_processing_jobs.sql`
  - `model_versions` có đủ 11 trường FR-001: UUID id, semver, private r2_key, labels/artifact hash, input signature, metrics, release eligibility, validation results, active và created_at
  - Unique semver/r2_key, partial unique index một model active và CHECK active → release_eligible
  - Bảng `processing_jobs` (id, clip_id, type, status, attempts, created_at)
  - Flyway V1→V3 và constraints đã chạy thật trên PostgreSQL 16 bằng `PostgresMigrationIT`
- [X] **T-1.2**: Tạo `V2026082301__quality_review_and_job_lifecycle.sql`
  - Bổ sung quality metrics/review audit cho `clips`; chuyển `processing_jobs.id` BIGINT → UUID mà vẫn giữ dữ liệu cũ
  - Ràng buộc lifecycle, tối đa ba attempts, một non-terminal job/clip và index recovery
  - Capability ẩn danh 256-bit chỉ lưu SHA-256; reservation 15 phút ràng buộc một cặp VIDEO/LANDMARK với participant, session và sign
  - Migration, FK/CHECK/unique và concurrency đã chạy thật trên PostgreSQL 16

### 2. Model Registry Backend (`P5-1`)

- [X] **T-2.1**: Entity + repository Model Registry
  - JSONB mappings, UUID, newest-first history, global pessimistic activation lock và DB constraints
- [X] **T-2.2**: DTO `ActiveModelDTO` và `ModelAdminDTO`
  - Public DTO không lộ metrics, participant code, object key hoặc credential
- [X] **T-2.3**: Canonical `LabelCatalog` + `OnnxModelInspector`
  - Canonical hash byte-for-byte theo Python `json.dumps`; xác nhận hash hiện tại `927342…bf2f`
  - Parse protobuf cấu trúc ONNX, Opset 17, metadata `label_hash` và tensor contract; không có runtime inference
- [X] **T-2.4**: `ModelMetricsValidator`
  - Schema/range, T-02 hard gate, subject-independent split, participant metadata và release gates
- [X] **T-2.5**: R2 private artifact storage + `ModelRegistryService`
  - Canonical keys `models/{semver}/model.onnx|metrics.json`, SHA-256 tự tính, rollback cleanup, duplicate/race protection, HEAD check và presigned GET 15 phút
- [X] **T-2.6**: Model Registry API
  - Public `GET /api/model/active`; admin multipart upload, paginated history và atomic activation
- [X] **T-2.7**: Model Registry tests
  - Canonical labels, ONNX contract, metadata/T-02/split, cleanup/activation, RBAC/error contract, full Spring context và PostgreSQL migration

### 3. Dataset Statistics Backend (`P5-2`)

- [X] **T-3.1**: DTO public/admin đúng contract FR-013..FR-015
- [X] **T-3.2**: Consent-scoped JDBC repository
  - Consent hiệu lực mới nhất; public dùng `publish_dataset`, admin dùng `use_in_project`
  - Join `clips.sign_id → signs.label_index`; aggregate status, contributor và bốn chiều metadata
- [X] **T-3.3**: `DatasetStatsService`
  - Công thức chuẩn, đủ 51 labels kể cả zero/idle, fail-closed 503 thay zero giả
  - Lọc per-subject model metrics theo publish consent, alias TEST-A/B và weighted aggregates
- [X] **T-3.4**: Public/admin controllers
  - `GET /api/stats/public` public; `GET /api/admin/stats` ADMIN-only
- [X] **T-3.5**: Stats tests
  - Unit consent/privacy/formula + JDBC fixture thực thi query latest-consent cho hai scope

### 4. Update Security Config

- [X] **T-4.1**: Security + stable error contract
  - Public routes permit-all; `/api/admin/**` yêu cầu ADMIN; 401/403 có code/correlationId
  - JWT/R2 secrets bắt buộc từ configuration, không còn dummy fallback

### 5. Cổng hoàn tất

- [X] **T-5.1**: Chỉ cập nhật `TIENDO.html` P5-1/P5-2 → `done` sau khi clean verify/package cuối cùng xanh

---

## Giai đoạn ② — FE Admin Dashboard (`P5-3`, chờ FE Shell của P2)

- [X] **T-6.1**: FE Admin Dashboard — bảng thống kê, biểu đồ clips per class
- [X] **T-6.2**: FE Quản lý phiên bản model — upload, xem lịch sử, nút kích hoạt

> Ghi chú triển khai: T-6.2 đã hoàn tất bằng panel registry dùng chung trong P5-3 và đồng thời
> đáp ứng T-8.2. Phạm vi FE còn lại của P5-5 chỉ là review queue T-8.1.

---

## Giai đoạn ③ — Quality Backend + FE (`P5-4`, `P5-5`)

### 7. Quality Control Backend (`P5-4`)

- [X] **T-7.1**: Entity `ProcessingJob.java` + durable UUID lifecycle tại `com.vsl.quality.entity`
- [X] **T-7.2**: Worker `QualityCheckWorker.java` (`@Async`)
  - Integrity: landmark object tồn tại, bounded-parse được `.vslm`, frame count khớp clip, sign tồn tại, timestamp đơn điệu và có wrist trajectory dùng được
  - Thống kê: duration/trajectory absolute z-score > 3 khi có ít nhất 10 clip ACCEPTED cùng sign
  - Dưới 10 reference thì ghi `SKIPPED_INSUFFICIENT_SAMPLE`; không lặp lại FPS, ánh sáng, bố cục hoặc pose/hand coverage của Recorder
  - Job tạo cùng transaction với clip, dispatch sau commit, retry tối đa ba lần và recovery PENDING/stale RUNNING
- [X] **T-7.3**: `QualityService.java` — quyết định tự động chỉ `ACCEPTED`/`NEEDS_REVIEW`, lưu metrics/audit và Micrometer metrics
- [X] **T-7.4**: `AdminQualityController.java`
  - `GET /api/admin/clips` phân trang, filter trước pagination và cấp private GET URL 15 phút
  - `PATCH /api/admin/clips/{id}` ADMIN-only, row-lock và audited ACCEPTED/REJECTED transition

### 8. FE Quality & Model Management (`P5-5`)

- [X] **T-8.1**: FE hàng đợi duyệt clip — xem video, chấp nhận/loại, ghi lý do
- [X] **T-8.2**: FE quản lý phiên bản model — lịch sử, kích hoạt (đã hoàn tất qua T-6.2/P5-3)

---

## Giai đoạn ④ — Transparency Page (`P5-6`, chờ FE Shell + số liệu P1)

- [X] **T-9.1**: FE trang minh bạch dataset — biểu đồ phân bố, số liệu tổng quan, metadata distribution
  - Public lazy route `/transparency` gọi `GET /api/stats/public`, khóa scope `PUBLIC_CONSENTED`, có loading/error/retry và generatedAt/scope
  - Hiển thị đủ aggregate, 51-class contract, bốn metadata axes, public model aliases/throughput/fixed limitations; null hoặc field thiếu dùng `Chưa công bố` không kèm unit thừa, không tự điền zero
  - Semantic progress/table fallback, responsive 375 px, focus-visible/reduced-motion/aria-current; contract/UI tests bao phủ privacy và missing metrics
- [X] **T-9.2**: Admin vocabulary validation (FR-D03) — thêm endpoint wrapper bắt buộc `dictionary_source`
  - `POST /api/admin/vocabulary/validate` ADMIN-only; normalize/validate mutation type, QIPEDC source, sign references và registered fluent verifier cho phrase/order
  - Stable 400 `INVALID_VOCABULARY_SOURCE` / `INVALID_PHRASE_ORDER`, 503 `VOCABULARY_PROVENANCE_UNAVAILABLE`; 401/403/ADMIN contract có WebMvc tests
  - Endpoint chỉ preflight, không ghi DB; schema/CRUD/seed vẫn thuộc P4-1 và phải gọi cùng validator trong mutation transaction

---

## Giai đoạn ⑤ — Tích hợp

- [ ] **T-10.1**: Đưa số liệu thật từ P1 (accuracy per person) lên trang minh bạch
- [ ] **T-10.2**: Chạy toàn bộ luồng end-to-end: upload model → activate → `/api/model/active` trả đúng → FE nạp
