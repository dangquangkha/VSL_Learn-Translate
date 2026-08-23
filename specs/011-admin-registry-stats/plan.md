# Implementation Plan: Admin Services (Model Registry, Quality Control & Dataset Statistics)

**Feature Branch**: `011-admin-registry-stats`
**Created**: 2026-08-19
**Updated**: 2026-08-23 — Bổ sung kế hoạch TDD và file boundary cho P5-5 review queue
**Owner**: Đức (P5)
**Spec**: [`specs/011-admin-registry-stats/spec.md`](spec.md)

---

## 1. Overview

P5 triển khai theo từng cổng: P5-1 `modelregistry`, P5-2 `stats`, P5-3 admin dashboard và P5-4 `quality` đã hoàn tất; review-queue/transparency frontend và admin vocabulary vẫn là các giai đoạn sau trong `tasks.md`. Backend tuân thủ lược đồ SRS §7.3, API verb SRS §7.2 và contract chi tiết của spec v3.

### Architecture Diagram
```
Client / FE                              Backend Spring Boot (P5)                     Storage
 ┌──────────────┐                         ┌──────────────────────────┐               ┌────────────┐
│ Public/FE    │─GET /api/model/active──► │  ModelRegistryController │──────────────►│ PostgreSQL │
 │ (P2 consume) │                         │  ModelRegistryService    │               │ model_     │
 └──────────────┘                         └──────────────────────────┘               │  versions  │
 ┌──────────────┐                         ┌──────────────────────────┐               │            │
 │ Public       │─GET /api/stats/public──►│  PublicStatsController   │               │ clips      │
 └──────────────┘                         │  DatasetStatsService     │──────────────►│ (quality_  │
 ┌──────────────┐                         └──────────────────────────┘               │  status,   │
 │ Admin        │─PATCH /api/admin/**────►│  AdminModelController    │               │  quality_  │
 │ Dashboard    │                         │  AdminQualityController  │               │  metrics)  │
 └──────────────┘                         │  AdminStatsController    │               │            │
                                          └──────────────────────────┘               │ processing │
                                                     │                               │  _jobs     │
                                              @Async Worker ────────────────────────►│            │
                                              (QualityCheckWorker)                   └────────────┘
                                                     │                               ┌────────────┐
                                                     └──────────────────────────────►│ Cloudflare │
                                                                                     │ R2 Storage │
                                                                                     └────────────┘
```

---

## 2. Conventions & Reuse

- **Mẫu code**: Tuân theo cấu trúc `com.vsl.auth` → Controller / DTO / Entity / Repository / Service.
- **Migration**: Tiếp nối `V1__init_users_schema.sql`, `V2__seed_admin_user.sql` → đánh số `V3__`, `V4__`…
- **Tên bảng**: Đúng SRS §7.3 — `model_versions` (không phải `model_version`), `clips` (không phải `recording_clips`), `processing_jobs`.
- **API verb**: Đúng SRS §7.2 — `PATCH` cho activate và review clip, không phải `POST`.
- **SecurityConfig**: Thêm permit cho `/api/model/active` và `/api/stats/public`.
- **R2 path**: `models/{semver}/model.onnx` + `metrics.json` (SRS §7.4).

---

## 3. Step-by-Step Execution

### Step 1: Database Migrations
- `V3__model_versions_and_processing_jobs.sql`: Tạo đủ 11 trường `model_versions`, JSONB validation metadata, unique semver/object key, ràng buộc một active model và `processing_jobs` foundation.
- `V2026082301__quality_review_and_job_lifecycle.sql`: bổ sung quality/review audit, UUID job lifecycle, recovery constraints và capability-scoped VIDEO/LANDMARK upload pairs; timestamp version tránh chiếm V4 khi hai migration V3 đã commit đang chờ nhóm điều phối.

### Step 2: Update SecurityConfig
- Sửa `SecurityConfig.java`: thêm `.requestMatchers("/api/model/active", "/api/stats/public").permitAll()`.

### Step 3: Model Registry Module (`com.vsl.modelregistry`)
- Entity/repository `ModelVersion` — map đủ schema v3, paginated newest-first history và global pessimistic activation lock.
- `LabelCatalog` + `OnnxModelInspector` — canonical label hash, protobuf structure, Opset 17 và exact tensor contract; không chạy inference.
- `ModelMetricsValidator` — schema/range, subject-independent split, T-02 evidence và activation gates.
- `ModelRegistryService` + private R2 storage — canonical object keys, SHA-256 tự tính, rollback cleanup, duplicate/race protection, HEAD check và presigned GET 15 phút.
- Controllers — public `GET /api/model/active`; ADMIN upload/history/activate.

### Step 4: Quality Module (`com.vsl.quality`)
- Entity `ProcessingJob.java` — durable UUID lifecycle, expected-attempt guard, tối đa ba attempts và row locking.
- Worker `QualityCheckWorker.java` — `@Async`; bounded-parse `.vslm`, kiểm tra object/frame/sign/timestamp/trajectory theo FR-008, rồi duration/trajectory z-score khi có ≥ 10 reference; không lặp Recorder FPS/lighting/pose-hand coverage.
- Coordinator/dispatcher/recovery — tạo job cùng transaction với clip, dispatch sau commit, quét PENDING và stale RUNNING bằng `FOR UPDATE SKIP LOCKED`.
- Services/controllers — persist metrics + audit; ADMIN queue có filter/pagination/private URLs và atomic ACCEPTED/REJECTED review.
- Direct-upload boundary — capability ẩn danh chỉ lưu hash, pair ID chung cho VIDEO/LANDMARK và presigned PUT ký `If-None-Match: *` để key write-once.

### Step 5: Stats Module (`com.vsl.stats`)
- DTOs `PublicStatsDTO.java`, `AdminStatsDTO.java` đúng public/admin contract.
- JDBC repository lấy consent hiệu lực mới nhất: public dùng `publish_dataset`, admin dùng `use_in_project`; join `clips.sign_id` sang `signs.label_index`.
- `DatasetStatsService` tính đúng công thức, trả đủ 51 labels, lọc/gán alias per-subject model metrics và fail closed bằng 503.
- Controllers — public `GET /api/stats/public`; ADMIN-only `GET /api/admin/stats`.

### Step 6: FE Clip Review Queue (`P5-5`, `T-8.1`)
- Mở rộng `frontend/src/services/adminService.ts` bằng contract typed cho `AdminClip`, page/filter và hai lời gọi:
  - `GET /api/admin/clips` luôn gửi `status=NEEDS_REVIEW`, `page`, `size`; chỉ gửi filter `signId`, `participantCode`, `from`, `to` đã được chuẩn hóa.
  - `PATCH /api/admin/clips/{id}` chỉ gửi `ACCEPTED` hoặc `REJECTED`; `REJECTED` phải có `rejectionReason` đã trim, tối đa 512 ký tự.
- Tạo component cô lập trong `frontend/src/components/admin/clip-review/`:
  - `clipReviewFilters.ts`: chuẩn hóa/validate filter trước request; từ thời điểm không được sau đến thời điểm.
  - `ClipReviewCard.tsx`: video private không autoplay, metadata/quality signals, inline confirmation cho ACCEPTED và form reason cho REJECTED.
  - `ClipReviewQueue.tsx`: loading/empty/error/success, retry, filter-before-pagination, refresh URL hết hạn, mutation state và phân trang.
  - `ClipReviewQueue.css`: layout desktop/mobile, focus-visible, disabled/danger states và reduced-motion-safe behavior theo style Admin hiện hữu.
- Chỉ chạm tối thiểu `frontend/src/pages/AdminPage.tsx`: mount `ClipReviewQueue` trước model registry; không đưa state review vào page lớn hơn 200 dòng.
- TDD trước implementation:
  1. Thêm Vitest + jsdom + Testing Library và script `npm.cmd test`.
  2. Viết contract tests cho query params/body và filter validation.
  3. Viết interaction test chứng minh REJECTED bị khóa khi reason rỗng, gửi reason hợp lệ, reload queue và hiển thị stable API error khi mutation lỗi.
  4. Chạy test để thấy fail vì API/component chưa tồn tại, rồi mới viết code tối thiểu cho xanh.

### Step 7: Admin Vocabulary Validation (FR-D03)
- Thêm validation `dictionary_source` non-empty trong endpoint admin vocabulary (wrap P4's module hoặc tạo `AdminVocabularyController`).

### Step 8: Verification & TIENDO.html
- Chạy `npm.cmd test`, `npm.cmd run lint`, `npm.cmd run build` cho frontend; giữ `mvn clean verify` và PostgreSQL Flyway integration test làm bằng chứng backend P5-4 hiện hữu, không sửa backend trong P5-5.
- Đối chiếu thủ công responsive 375 px, keyboard focus, empty/loading/error, presigned URL hết hạn và transition race 409 nếu môi trường browser/backend thật sẵn sàng.
- Chỉ cập nhật `TIENDO.html` (P5-5 → `done`, P5-6 → `doing`) và `tasks.md` T-8.1 → `[X]` sau khi frontend test/lint/build cuối cùng đều xanh.

---

## 4. Risks & Mitigations

| Risk | Mitigation |
|---|---|
| Xung đột Flyway migration number với P3/P4 | Kiểm tra `db/migration/` trước khi commit. Dùng timestamp-based nếu cần. |
| Bảng `clips` chưa tồn tại khi P5 chạy migration | Dùng `IF NOT EXISTS` / `IF EXISTS`. Phối hợp với P3 để chốt thứ tự migration. |
| Quality outlier detection cần đủ mẫu | Bỏ qua tầng thống kê (z-score, trajectory) nếu số mẫu cùng nhãn < 10. Chỉ áp dụng tầng kỹ thuật. |
| `GET /api/model/active` bị gọi nhiều | `@Cacheable` + `@CacheEvict` khi activate model mới. |
| Presigned video URL hết hạn trong lúc ADMIN đang duyệt | Hiển thị expiry, không autoplay/preload toàn bộ video và cung cấp refresh để lấy page cùng filter với URL mới. |
| Hai ADMIN cùng duyệt một clip | Backend row-lock/transition là nguồn sự thật; UI hiển thị stable `INVALID_QUALITY_TRANSITION` rồi cho phép reload queue, không tự ghi đè. |
