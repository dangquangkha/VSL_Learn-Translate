# Chế độ Học — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dựng trọn chế độ Học (P4-1…P4-6) — hai module backend, bốn màn frontend — đồng thời vá hợp đồng ONNX đang lệch pha giữa frontend và ai_pipeline.

**Architecture:** Backend Spring Boot thêm hai module `vocabulary` (danh mục ký hiệu, công khai) và `learning` (lượt luyện + Leitner, cần JWT), theo đúng khuôn module `auth` sẵn có. Frontend thêm bốn route dưới `/learn`, dùng lại `shared/landmarks/` cho thu và phát khung xương, `useVslWorker` cho suy luận. Điểm số tính hoàn toàn ở máy người dùng; chỉ số nguyên và mã nhãn rời khỏi trình duyệt.

**Tech Stack:** Java 21 · Spring Boot · Flyway · JPA · H2 (test) · React 18 · TypeScript · Vite · Vitest · onnxruntime-web · @mediapipe/tasks-vision 1.0.1

**Spec:** [`specs/008-vocabulary-learning/spec.md`](./spec.md)

## Global Constraints

- Landmark và khung hình webcam **không bao giờ** rời khỏi máy người dùng. Chỉ `score`, `predictedLabel`, `confidence`, `signCode` được gửi lên backend. (NFR-008-01, SRS NFR-S03)
- Hợp đồng ONNX là **3 tensor**: `landmarks` float32 `[1,60,75,4]`, `mask` float32 `[1,60,3]`, `timestamps` float32 `[1,60]` → output `logits` float32 `[1,51]`.
- Hằng số nguồn sự thật ở `ai_pipeline/models/vsl_classifier_v2.py`: `NUM_FRAMES_IN=60`, `NUM_POINTS_RAW=75`, `VALUES_PER_POINT=4`, `NUM_MASK_CH=3`, `NUM_CLASSES=51`.
- Ngưỡng chấm điểm: `PASS >= 70`, `NEAR 40..69`, `FAIL < 40`. Giãn cách Leitner theo bậc (ngày): `{1:0, 2:1, 3:3, 4:7, 5:14}`. Bậc chạy 1…5.
- 10 ký hiệu trong phạm vi, đúng thứ tự `labelIndex`: `chao`(1), `xin_loi`(3), `tam_biet`(4), `bo`(22), `me`(23), `them`(42), `mu_chu`(43), `buc_minh`(44), `nuoc_viet_nam`(45), `nguoi_nuoc_ngoai`(46).
- Sáu ký hiệu **có** clip mẫu: `chao`, `xin_loi`, `tam_biet`, `bo`, `me`, `mu_chu`. Bốn ký hiệu còn lại `reference_clip_path = NULL`.
- **Không bịa mô tả cách thực hiện ký hiệu.** `description_vi` để `NULL`. (SRS §L-4)
- Mã mới phải có test đi kèm (AGENTS.md §4). Không sửa test cho qua, không comment-out test.
- Múi giờ nghiệp vụ: `Asia/Ho_Chi_Minh`.
- Ngôn ngữ commit message và tài liệu: tiếng Việt, theo quy ước Conventional Commits đang dùng trong repo.

---

## Bản đồ file

| File | Trách nhiệm | Task |
|---|---|---|
| `backend/.../db/migration/V4__model_versions_and_processing_jobs.sql` | Đổi tên từ `V3__`, gỡ trùng version | T1 |
| `backend/.../db/migration/V5__vocabulary_and_learning.sql` | 3 bảng + seed 10 ký hiệu | T3 |
| `backend/src/test/java/com/vsl/MigrationIntegrityTest.java` | Chạy Flyway thật, bắt trùng version | T1 |
| `frontend/vite.config.ts` · `tsconfig.json` · `vitest.config.ts` | Alias `@shared` | T2 |
| `frontend/public/reference/*.vslm` | 6 clip mẫu | T2 |
| `backend/.../auth/security/SecurityConfig.java` | Mở `/api/signs/**` công khai, chốt `/api/practice/**` cần JWT | T3 |
| `frontend/src/workers/vslWorker.ts` · `types/landmarks.ts` · `hooks/useVslWorker.ts` · `hooks/useSlidingWindow.ts` | Hợp đồng ONNX 3 tensor | T4 |
| `shared/landmarks/vslmReader.ts` · `skeletonPlayer.ts` | Đọc `.vslm`, phát chậm | T5 |
| `backend/src/main/java/com/vsl/learning/**` | Leitner, lượt luyện, tiến độ | T6 |
| `backend/src/main/java/com/vsl/vocabulary/**` | Danh mục ký hiệu công khai | T7 |
| `frontend/src/pages/PracticePage.tsx` · `hooks/usePracticeScorer.ts` | Màn luyện tập | T8 |
| `frontend/src/pages/LearnPage.tsx` · `SignDetailPage.tsx` · `ProgressPage.tsx` · `services/learningService.ts` | Ba màn còn lại | T9 |
| `frontend/src/App.tsx` | 4 route mới | T10 |

## Thứ tự thi hành

```
Đợt 0 (tuần tự, người điều phối tự làm):   T0 → T1 → T2 → T3
Đợt 1 (song song, 4 agent):                T4  T5  T6  T7
Đợt 2 (song song, 2 agent):                T8  T9
Đợt 3 (tuần tự, người điều phối):          T10 → T11
```

**Quy tắc chống giẫm chân:** T4…T9 **không được** sửa `App.tsx`, `SecurityConfig.java`, bất kỳ file `db/migration/`, `vite.config.ts`, `tsconfig.json`, `vitest.config.ts`, `package.json`, `TIENDO.html`. Những file đó thuộc đợt 0 và đợt 3. Task nào thấy cần sửa file dùng chung thì **dừng và báo**, không tự sửa.

---

## Đợt 0 — Nền tảng (người điều phối)

### Task 0: Nhánh làm việc và đổi phân công

**Files:**
- Modify: `TIENDO.html` (khối `BEGIN STATUS DATA`)
- Modify: `PHAN_CONG.md:5`, `PHAN_CONG.md:71`, `PHAN_CONG.md:145`

- [ ] **Step 1: Tạo nhánh**

```bash
git checkout main && git pull
git checkout -b feat/008-che-do-hoc
```

- [ ] **Step 2: Đổi chủ lane P4 trong TIENDO.html**

Trong khối `BEGIN STATUS DATA`, đổi `{ id:"P4", name:"Hùng", role:"Chế độ Học", tasks:[` thành `{ id:"P4", name:"Tài", role:"Chế độ Học", tasks:[`. Giữ nguyên mã task `P4-1`…`P4-6`.

- [ ] **Step 3: Đổi P2-2 và P2-4 về `doing`**

Hai task này đang ghi `done` nhưng đường suy luận chưa từng chạy với model thật (spec §8 quyết định 6). Đổi `status:"done"` → `status:"doing"` trên đúng hai dòng `id:"P2-2"` và `id:"P2-4"`.

- [ ] **Step 4: Cập nhật `updated` / `updatedBy`**

- [ ] **Step 5: Đổi phân công trong PHAN_CONG.md**

Dòng 5, 71: `P4 Hùng` → `P4 Tài`. Tiêu đề §5 dòng 145: `### P4 (Hùng) — Chế độ Học` → `### P4 (Tài) — Chế độ Học`.

- [ ] **Step 6: Commit**

```bash
git add TIENDO.html PHAN_CONG.md specs/008-vocabulary-learning/
git commit -m "docs(008): chuyển lane P4 sang Tài + spec/plan chế độ Học"
```

---

### Task 1: Gỡ trùng version Flyway (FR-008-P01, P02)

**Files:**
- Rename: `backend/src/main/resources/db/migration/V3__model_versions_and_processing_jobs.sql` → `V4__model_versions_and_processing_jobs.sql`
- Create: `backend/src/test/java/com/vsl/MigrationIntegrityTest.java`

**Interfaces:**
- Produces: thứ tự migration hợp lệ `V1 → V2 → V3(collection) → V4(model registry) → V2026082301(quality) → V5(vocabulary+learning)`. Task 3 dựa vào việc `V5` là số kế tiếp còn trống.

- [ ] **Step 1: Viết test đỏ trước khi đổi tên**

```java
package com.vsl;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.DataSourceBuilder;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Chạy Flyway THẬT trên H2. ApplicationContextTest tắt Flyway nên không bắt
 * được trùng số version — hai file cùng V3 đã lọt vào main qua PR #6 và #13.
 */
class MigrationIntegrityTest {

    private DataSource h2() {
        return DataSourceBuilder.create()
                .url("jdbc:h2:mem:vsl-migration-" + System.nanoTime()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
                .driverClassName("org.h2.Driver")
                .username("sa").password("")
                .build();
    }

    @Test
    void toanBoMigrationApDungSachTheoThuTu() {
        Flyway flyway = Flyway.configure()
                .dataSource(h2())
                .locations("classpath:db/migration")
                .load();

        assertThatCode(flyway::migrate).doesNotThrowAnyException();
        assertThat(flyway.info().applied()).isNotEmpty();
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận nó ĐỎ**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B test -Dtest=MigrationIntegrityTest
```

Kỳ vọng: FAIL với `FlywayException: Found more than one migration with version 3`.

- [ ] **Step 3: Đổi tên file migration**

```bash
git mv backend/src/main/resources/db/migration/V3__model_versions_and_processing_jobs.sql \
       backend/src/main/resources/db/migration/V4__model_versions_and_processing_jobs.sql
```

- [ ] **Step 4: Chạy lại, xác nhận XANH**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B test -Dtest=MigrationIntegrityTest
```

- [ ] **Step 5: Chạy toàn bộ backend test**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B clean test
```

Kỳ vọng: 112 test xanh (111 cũ + 1 mới).

- [ ] **Step 6: Commit**

```bash
git add -A backend/src
git commit -m "fix(be): gỡ trùng version Flyway V3, thêm test chạy migration thật"
```

---

### Task 2: Nối `@shared` vào frontend + chép clip mẫu (FR-008-P03, P04, §5.6)

**Files:**
- Modify: `frontend/vite.config.ts`, `frontend/tsconfig.json`, `frontend/vitest.config.ts`, `frontend/package.json`
- Create: `frontend/public/reference/{chao,xin_loi,tam_biet,bo,me,mu_chu}.vslm`
- Create: `scripts/chon_clip_mau.py`

**Interfaces:**
- Produces: `import { ... } from '@shared/landmarks'` resolve được ở cả `vite build`, `tsc` và `vitest`. T5, T8, T9 đều dựa vào đây.

- [ ] **Step 1: Thêm alias vào `vite.config.ts`**

Trong `resolve.alias`, thêm `'@shared': path.resolve(__dirname, '../shared')` cạnh `'@'` đang có. Thêm `server.fs.allow: ['..']` để Vite dev đọc được thư mục ngoài root.

- [ ] **Step 2: Thêm path + include vào `tsconfig.json`**

Thêm `"@shared/*": ["../shared/*"]` vào `paths`, và đổi `"include": ["src"]` thành `"include": ["src", "../shared"]`.

- [ ] **Step 3: Thêm alias vào `vitest.config.ts`**

`vitest.config.ts` hiện **không có** `resolve.alias` nào cả — kể cả `@`. Thêm cả hai:

```ts
resolve: {
  alias: {
    '@': path.resolve(__dirname, './src'),
    '@shared': path.resolve(__dirname, '../shared'),
  },
},
```

- [ ] **Step 4: Thêm phụ thuộc MediaPipe**

```bash
cd frontend && npm install --save-exact @mediapipe/tasks-vision@1.0.1
```

Phải đúng `1.0.1` để khớp `tools/recorder-lite`.

- [ ] **Step 5: Viết script chọn clip đại diện**

`scripts/chon_clip_mau.py` — với mỗi mã trong sáu ký hiệu có clip, đọc header `.vslm` (uint32 LE độ dài + JSON UTF-8) của mọi file trong `data/raw/**`, chọn clip có `frame_count` gần trung vị nhất; hoà thì lấy `recorded_at` sớm nhất; chép sang `frontend/public/reference/{code}.vslm`. In ra bảng đã chọn.

- [ ] **Step 6: Chạy script và kiểm tra kết quả**

```bash
py -3 scripts/chon_clip_mau.py
ls -la frontend/public/reference/
```

Kỳ vọng: đúng 6 file, mỗi file > 10KB.

- [ ] **Step 7: Xác nhận build và test frontend vẫn xanh**

```bash
cd frontend && npm run build && npm run lint && npm test
```

- [ ] **Step 8: Commit**

```bash
git add frontend/vite.config.ts frontend/tsconfig.json frontend/vitest.config.ts \
        frontend/package.json frontend/package-lock.json \
        frontend/public/reference scripts/chon_clip_mau.py
git commit -m "chore(fe): nối alias @shared, thêm mediapipe, chép 6 clip mẫu"
```

---

### Task 3: Schema + seed + security (§5.1, §5.2, §5.3, FR-008-32)

**Files:**
- Create: `backend/src/main/resources/db/migration/V5__vocabulary_and_learning.sql`
- Modify: `backend/src/main/java/com/vsl/auth/security/SecurityConfig.java`

**Interfaces:**
- Produces: ba bảng `signs`, `practice_attempts`, `user_sign_progress` đúng §5.1–5.3; 10 dòng seed. T6 và T7 map entity lên đúng các cột này và **không** tự tạo migration nào nữa.

- [ ] **Step 1: Viết migration**

Ba bảng đúng cột và ràng buộc ở spec §5.1–5.3, kèm `CHECK (score BETWEEN 0 AND 100)`, `CHECK (leitner_box BETWEEN 1 AND 5)`, index `(user_id, created_at DESC)` và `(user_id, sign_id)`, khoá chính tổ hợp `(user_id, sign_id)` cho `user_sign_progress`.

Seed 10 dòng `signs` với `description_vi = NULL`, `reference_clip_path = '/reference/{code}.vslm'` cho sáu ký hiệu có clip và `NULL` cho bốn ký hiệu còn lại, `topic` theo FR-008-02, `display_order` chạy từ 1 trong mỗi chủ đề.

- [ ] **Step 2: Chạy MigrationIntegrityTest, xác nhận xanh**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B test -Dtest=MigrationIntegrityTest
```

- [ ] **Step 3: Mở quyền trong SecurityConfig**

Thêm `/api/signs/**` vào nhóm `permitAll()` (công khai, FR-008-04). Thêm `/api/practice/**` vào nhóm `.authenticated()`. Giữ nguyên mọi rule sẵn có.

- [ ] **Step 4: Chạy toàn bộ backend test**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B clean test
```

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat(be): schema vocabulary + learning, seed 10 ký hiệu QIPEDC"
```

---

## Đợt 1 — Bốn task song song

### Task 4 [sonnet]: Vá hợp đồng ONNX 3 tensor (FR-008-P07, P08, AC-17, AC-18)

**Files:**
- Modify: `frontend/src/types/landmarks.ts`
- Modify: `frontend/src/workers/vslWorker.ts`
- Modify: `frontend/src/hooks/useVslWorker.ts`
- Modify: `frontend/src/hooks/useSlidingWindow.ts`
- Modify: `frontend/src/pages/TranslatePage.tsx` (chỉ đủ để biên dịch lại)
- Modify: `frontend/public/models/README.md`
- Create: `frontend/public/models/vsl_model.onnx` (chép từ `models/vsl_classifier_dummy_v2.onnx`)
- Create: `frontend/tests/onnxContract.test.ts`

**Bối cảnh — đọc kỹ trước khi sửa:**

Frontend đang tự chế kiểu `LandmarkFrame` (55 điểm × 3 giá trị) dựng theo một hợp đồng ONNX **đã bị loại bỏ**. Hợp đồng thật là 3 tensor, và `FrameSample` trong `shared/landmarks/types.ts` đã khớp sẵn: `points` là `Float32Array` dài 300 = 75 điểm × 4 giá trị, `mask` là 3 kênh, `timestampSec` là giây. Ánh xạ 1-1:

| Tensor ONNX | Nguồn |
|---|---|
| `landmarks` `[1,60,75,4]` | nối `frames[i].points` của 60 khung |
| `mask` `[1,60,3]` | `frames[i].mask` |
| `timestamps` `[1,60]` | `frames[i].timestampSec` |

Vì vậy **không** viết hàm chuyển đổi từ `LandmarkFrame`. Đổi worker sang nhận thẳng `FrameSample[]` từ `@shared/landmarks`.

**Interfaces:**
- Consumes: `FrameSample`, `FrameMask` từ `@shared/landmarks` (alias đã nối ở T2).
- Produces:
  ```ts
  // types/landmarks.ts
  export type WorkerInMessage =
    | { type: 'INIT'; modelUrl: string }
    | { type: 'INFER'; frames: FrameSample[] }   // đúng 60 khung
  export type WorkerOutMessage =
    | { type: 'READY' }
    | { type: 'RESULT'; probs: Float32Array; topLabel: string; confidence: number }
    | { type: 'ERROR'; message: string }

  // hooks/useVslWorker.ts — thêm probs vào giá trị trả về
  interface UseVslWorkerReturn {
    status: WorkerStatus
    error: string | null
    topLabel: string
    confidence: number
    probs: Float32Array | null      // MỚI — vector 51 xác suất, T8 cần
    infer: (frames: FrameSample[]) => void
    loadModel: (modelUrl: string) => void
  }

  // hooks/useSlidingWindow.ts
  export const WINDOW_SIZE = 60      // đổi từ 32
  ```
  T8 dựa vào `probs` và `WINDOW_SIZE`.

**Lưu ý:** trường cũ tên `logits` thực ra đã chứa **xác suất** sau softmax. Đổi tên thành `probs` cho đúng, và **không** áp softmax lần hai ở nơi tiêu thụ.

- [ ] **Step 1: Chép model giả vào frontend**

```bash
cp models/vsl_classifier_dummy_v2.onnx frontend/public/models/vsl_model.onnx
ls -la frontend/public/models/
```

Nếu file nguồn không tồn tại, sinh lại: `py -3 -m ai_pipeline.export.export_onnx`.

- [ ] **Step 2: Viết test hợp đồng — phải ĐỎ**

Tạo `frontend/tests/onnxContract.test.ts`. Test này chốt hợp đồng ở một chỗ để lệch pha không tái diễn (AC-18):

```ts
import { describe, it, expect } from 'vitest'
import { WINDOW_SIZE } from '../src/hooks/useSlidingWindow'

// Hợp đồng ONNX — nguồn sự thật: ai_pipeline/models/vsl_classifier_v2.py
const NUM_FRAMES_IN = 60
const NUM_POINTS_RAW = 75
const VALUES_PER_POINT = 4
const NUM_MASK_CH = 3
const NUM_CLASSES = 51

describe('hợp đồng ONNX 3 tensor', () => {
  it('cửa sổ trượt cắt đúng số khung model nhận', () => {
    expect(WINDOW_SIZE).toBe(NUM_FRAMES_IN)
  })

  it('FrameSample.points khớp một khung landmarks', () => {
    expect(NUM_POINTS_RAW * VALUES_PER_POINT).toBe(300)
  })

  it('kích thước ba tensor đúng hợp đồng', () => {
    expect(NUM_FRAMES_IN * NUM_POINTS_RAW * VALUES_PER_POINT).toBe(18_000)
    expect(NUM_FRAMES_IN * NUM_MASK_CH).toBe(180)
    expect(NUM_FRAMES_IN).toBe(60)
    expect(NUM_CLASSES).toBe(51)
  })
})
```

- [ ] **Step 3: Chạy test, xác nhận ĐỎ**

```bash
cd frontend && npx vitest run tests/onnxContract.test.ts
```

Kỳ vọng: FAIL ở `WINDOW_SIZE` (đang là 32).

- [ ] **Step 4: Sửa `types/landmarks.ts`**

Thay `LandmarkFrame` bằng re-export `FrameSample` từ `@shared/landmarks`; sửa `WorkerInMessage` / `WorkerOutMessage` đúng khối Produces ở trên; xoá bình luận mô tả hợp đồng `[1,60,55,3]` đã sai.

- [ ] **Step 5: Sửa `vslWorker.ts` dựng ba tensor**

Thay `flattenFrames` bằng ba hàm dựng tensor từ `FrameSample[]`; đệm hoặc cắt về đúng 60 khung; truyền `{ landmarks, mask, timestamps }` vào `session.run`; đọc output theo tên `logits`.

- [ ] **Step 6: Sửa `useSlidingWindow.ts`** — `WINDOW_SIZE = 60`, cập nhật bình luận.

- [ ] **Step 7: Sửa `useVslWorker.ts`** — thêm state `probs`, đưa vào giá trị trả về.

- [ ] **Step 8: Sửa `TranslatePage.tsx` cho biên dịch lại**

Đổi `makeMockFrame` thành hàm sinh `FrameSample` giả (`points` là `Float32Array(300)`, `mask` 3 kênh, `timestampSec` tăng dần). Chỉ sửa đủ để `tsc` xanh — **không** làm lại tính năng của trang này, nó thuộc lane P2.

- [ ] **Step 9: Chạy test + build + lint**

```bash
cd frontend && npm test && npm run build && npm run lint
```

- [ ] **Step 10: Commit**

```bash
git add frontend/src frontend/tests frontend/public/models
git commit -m "fix(fe): vá hợp đồng ONNX sang 3 tensor 60x75x4, nạp được model giả"
```

---

### Task 5 [haiku]: Đọc `.vslm` và phát chậm (FR-008-P05, P06, AC-14)

**Files:**
- Create: `shared/landmarks/vslmReader.ts`
- Modify: `shared/landmarks/skeletonPlayer.ts`
- Modify: `shared/landmarks/index.ts`
- Create: `frontend/tests/vslmReader.test.ts`

**Bối cảnh:** `shared/landmarks/vslmWriter.ts` đã có đường **ghi**. Task này viết đường **đọc** đối xứng. Đọc `vslmWriter.ts` trước để lấy đúng thứ tự byte.

Định dạng nhị phân, tất cả số little-endian:
```
[uint32 headerLen][header JSON UTF-8, headerLen byte]
[Float32 landmarks: frameCount × 300]
[Float32 timestamps: frameCount]
[uint8 mask: frameCount × 3]
```

**Interfaces:**
- Produces:
  ```ts
  // shared/landmarks/vslmReader.ts
  export interface VslmReadResult {
    header: VslmHeader          // kiểu sẵn có trong vslmWriter.ts
    frames: FrameSample[]
  }
  export function readVslmFile(buffer: ArrayBuffer): VslmReadResult

  // shared/landmarks/skeletonPlayer.ts — thêm trường vào options sẵn có
  export interface SkeletonPlayerOptions {
    canvas: HTMLCanvasElement
    frames: FrameSample[]
    mirror?: boolean
    /** Hệ số tốc độ phát. 1 = thời gian thực, 0.5 = chậm một nửa. Mặc định 1. */
    speed?: number
  }
  ```
  T9 dùng cả hai.

- [ ] **Step 1: Viết test round-trip — phải ĐỎ**

```ts
import { describe, it, expect } from 'vitest'
import { buildVslmFile } from '@shared/landmarks'
import { readVslmFile } from '@shared/landmarks'
import type { FrameSample } from '@shared/landmarks'

function khungGia(n: number): FrameSample[] {
  return Array.from({ length: n }, (_, i) => ({
    points: Float32Array.from({ length: 300 }, (_, j) => (i * 300 + j) / 1000),
    mask: [1, i % 2, 1] as [number, number, number],
    timestampSec: i / 30,
  }))
}

describe('readVslmFile', () => {
  it('đọc lại đúng dữ liệu đã ghi', async () => {
    const frames = khungGia(5)
    const file = buildVslmFile({
      participantCode: 'p9', signCode: 'chao', labelIndex: 1, frames,
      durationMs: 167, fpsAvg: 30, videoWidth: 1280, videoHeight: 720,
      recordedAt: '2026-08-23T00:00:00.000Z', recorderVersion: 'test-1',
    })
    const doc = readVslmFile(await file.blob.arrayBuffer())

    expect(doc.header.sign_code).toBe('chao')
    expect(doc.header.label_index).toBe(1)
    expect(doc.frames).toHaveLength(5)
    for (let i = 0; i < 5; i++) {
      expect(doc.frames[i].timestampSec).toBeCloseTo(frames[i].timestampSec, 6)
      expect(doc.frames[i].mask).toEqual(frames[i].mask)
      for (let j = 0; j < 300; j++) {
        expect(doc.frames[i].points[j]).toBeCloseTo(frames[i].points[j], 6)
      }
    }
  })

  it('ném lỗi rõ ràng khi buffer không phải vslm', () => {
    expect(() => readVslmFile(new ArrayBuffer(8))).toThrow(/vslm/i)
  })
})
```

- [ ] **Step 2: Chạy test, xác nhận ĐỎ** — `cd frontend && npx vitest run tests/vslmReader.test.ts`. Kỳ vọng: FAIL, `readVslmFile` chưa tồn tại.

- [ ] **Step 3: Viết `vslmReader.ts`** — đọc `uint32` độ dài header, `TextDecoder` phần JSON, rồi ba khối số theo đúng thứ tự trên. Kiểm `header.format === 'vslm'`, ném `Error` nếu sai.

- [ ] **Step 4: Chạy test, xác nhận XANH.**

- [ ] **Step 5: Thêm `speed` vào `playSkeleton`** — chia thời gian trôi cho `speed` khi tính khung hiện tại; `speed` mặc định 1; giá trị ≤ 0 coi như 1.

- [ ] **Step 6: Viết test cho `speed`**

```ts
it('speed 0.5 làm một vòng phát dài gấp đôi', () => {
  // Kiểm bằng hàm tính chỉ số khung theo thời gian trôi, không cần canvas thật.
  // Nếu playSkeleton chưa tách hàm đó ra, hãy export nó để test được.
})
```

Tách hàm thuần `chiSoKhungTaiThoiDiem(frames, elapsedSec, speed): number` ra khỏi vòng `requestAnimationFrame` rồi export, để test không cần canvas.

- [ ] **Step 7: Export cả hai từ `index.ts`.**

- [ ] **Step 8: Chạy `npm test && npm run build && npm run lint` trong `frontend`.**

- [ ] **Step 9: Commit**

```bash
git add shared/landmarks frontend/tests/vslmReader.test.ts
git commit -m "feat(shared): đọc file .vslm + tuỳ chọn tốc độ cho playSkeleton"
```

---

### Task 6 [sonnet]: Module backend `learning` (P4-4, P4-5)

**Files:**
- Create: `backend/src/main/java/com/vsl/learning/entity/PracticeAttempt.java`
- Create: `backend/src/main/java/com/vsl/learning/entity/UserSignProgress.java`
- Create: `backend/src/main/java/com/vsl/learning/entity/Verdict.java`
- Create: `backend/src/main/java/com/vsl/learning/service/LeitnerScheduler.java`
- Create: `backend/src/main/java/com/vsl/learning/service/PracticeService.java`
- Create: `backend/src/main/java/com/vsl/learning/service/ProgressService.java`
- Create: `backend/src/main/java/com/vsl/learning/repository/PracticeAttemptRepository.java`
- Create: `backend/src/main/java/com/vsl/learning/repository/UserSignProgressRepository.java`
- Create: `backend/src/main/java/com/vsl/learning/controller/PracticeController.java`
- Create: `backend/src/main/java/com/vsl/learning/dto/*.java`
- Create: `backend/src/test/java/com/vsl/learning/**`

**Bối cảnh:** Dùng module `com/vsl/auth/` làm khuôn mẫu (PHAN_CONG §5.1 chỉ định). Bảng đã tạo ở T3 — **không** viết migration mới. `users.id` là `BIGSERIAL` → `Long`.

**Interfaces:**
- Consumes: bảng `signs`, `practice_attempts`, `user_sign_progress` (T3); `Role.LEARNER`; `ErrorResponse` sẵn có trong `com.vsl.auth.dto`.
- Produces:
  ```java
  public enum Verdict { PASS, NEAR, FAIL }

  public final class LeitnerScheduler {
      public static Verdict verdictFor(int score);          // 70+ PASS, 40..69 NEAR, <40 FAIL
      public static int nextBox(int currentBox, Verdict v); // PASS +1 max 5, NEAR giữ, FAIL về 1
      public static Instant dueAt(Instant practicedAt, int box); // 0/1/3/7/14 ngày
  }
  ```

- [ ] **Step 1: Viết `LeitnerSchedulerTest` — phải ĐỎ**

```java
package com.vsl.learning.service;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;

class LeitnerSchedulerTest {

    @Test void diem70TroLenLaDat() {
        assertThat(LeitnerScheduler.verdictFor(70)).isEqualTo(Verdict.PASS);
        assertThat(LeitnerScheduler.verdictFor(100)).isEqualTo(Verdict.PASS);
    }

    @Test void diem40Den69LaGanDung() {
        assertThat(LeitnerScheduler.verdictFor(40)).isEqualTo(Verdict.NEAR);
        assertThat(LeitnerScheduler.verdictFor(69)).isEqualTo(Verdict.NEAR);
    }

    @Test void duoi40LaChuaDung() {
        assertThat(LeitnerScheduler.verdictFor(39)).isEqualTo(Verdict.FAIL);
        assertThat(LeitnerScheduler.verdictFor(0)).isEqualTo(Verdict.FAIL);
    }

    @Test void datThiLenMotBacVaChanTranTaiBac5() {
        assertThat(LeitnerScheduler.nextBox(1, Verdict.PASS)).isEqualTo(2);
        assertThat(LeitnerScheduler.nextBox(5, Verdict.PASS)).isEqualTo(5);
    }

    @Test void ganDungThiGiuNguyenBac() {
        assertThat(LeitnerScheduler.nextBox(3, Verdict.NEAR)).isEqualTo(3);
    }

    @Test void chuaDungThiVeBac1() {
        assertThat(LeitnerScheduler.nextBox(5, Verdict.FAIL)).isEqualTo(1);
    }

    @Test void gianCachDungTheoBac() {
        Instant t = Instant.parse("2026-08-23T10:00:00Z");
        assertThat(LeitnerScheduler.dueAt(t, 1)).isEqualTo(t);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 2)).toDays()).isEqualTo(1);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 3)).toDays()).isEqualTo(3);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 4)).toDays()).isEqualTo(7);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 5)).toDays()).isEqualTo(14);
    }
}
```

- [ ] **Step 2: Chạy, xác nhận ĐỎ** — `mvn -B test -Dtest=LeitnerSchedulerTest`.
- [ ] **Step 3: Viết `Verdict` và `LeitnerScheduler` tối thiểu cho test xanh.**
- [ ] **Step 4: Chạy lại, xác nhận XANH.**
- [ ] **Step 5: Commit** — `git commit -m "feat(learning): logic Leitner + ngưỡng chấm điểm"`.

- [ ] **Step 6: Viết test cho `PracticeService`** — phủ AC-07 (FAIL đưa bậc về 1, `due_at` = thời điểm luyện), AC-08 (bỏ qua `userId` trong body), AC-09 (score 150 → `IllegalArgumentException`), FR-008-30 (`signCode` lạ → không tạo ký hiệu mới), FR-008-31 (verdict tự tính, không nhận từ client).
- [ ] **Step 7: Chạy, xác nhận ĐỎ. Viết entity, repository, `PracticeService`. Chạy lại, xác nhận XANH. Commit.**

- [ ] **Step 8: Viết test cho `ProgressService.streakDays`** — phủ đủ AC-10a…AC-10d. Quy tắc ở spec FR-008-22, đọc nguyên văn, **không** tự diễn giải khác. Múi giờ `Asia/Ho_Chi_Minh`.
- [ ] **Step 9: Chạy ĐỎ → viết `ProgressService` → chạy XANH → commit.**

- [ ] **Step 10: Viết `PracticeControllerWebSecurityTest`** — phủ FR-008-32 (chưa đăng nhập → 401) và FR-008-28 (score ngoài 0…100 → 400 đúng khuôn `ErrorResponse`). Lấy `ModelRegistryWebSecurityTest` làm mẫu.
- [ ] **Step 11: Viết controller + DTO cho test xanh. `POST /api/practice/attempts` và `GET /api/practice/progress` đúng contract spec §5.4. Danh tính lấy từ `SecurityContext`, không từ body.**
- [ ] **Step 12: Chạy toàn bộ `mvn -B clean test`, commit.**

---

### Task 7 [haiku]: Module backend `vocabulary` (P4-1)

**Files:**
- Create: `backend/src/main/java/com/vsl/vocabulary/entity/Sign.java`
- Create: `backend/src/main/java/com/vsl/vocabulary/repository/SignRepository.java`
- Create: `backend/src/main/java/com/vsl/vocabulary/service/SignService.java`
- Create: `backend/src/main/java/com/vsl/vocabulary/controller/SignController.java`
- Create: `backend/src/main/java/com/vsl/vocabulary/dto/SignSummaryDTO.java`, `SignDetailDTO.java`, `TopicGroupDTO.java`
- Create: `backend/src/test/java/com/vsl/vocabulary/SignServiceTest.java`, `SignControllerTest.java`

**Bối cảnh:** Thư mục `com/vsl/vocabulary/` **đã tồn tại** với phần validation của P5 (`AdminVocabularyController`, `VocabularyMutationValidator`). **Không sửa, không xoá** những file đó — chỉ thêm file mới bên cạnh. Bảng `signs` đã tạo và seed ở T3, **không** viết migration.

**Interfaces:**
- Consumes: bảng `signs` (T3).
- Produces: `GET /api/signs` và `GET /api/signs/{code}` đúng contract spec §5.4. T9 gọi hai endpoint này.
  ```java
  public record SignSummaryDTO(String code, int labelIndex, String displayNameVi,
                               boolean hasReferenceClip, String dictionarySource) {}
  public record TopicGroupDTO(String topic, List<SignSummaryDTO> signs) {}
  public record SignDetailDTO(String code, int labelIndex, String displayNameVi,
                              String topic, String descriptionVi,
                              String referenceClipPath, String dictionarySource) {}
  ```

**Ràng buộc quan trọng:** hai endpoint này **công khai** và **không bao giờ** trả tiến độ người học. Không đọc JWT, không thêm trường tiến độ. Badge tiến độ do frontend ghép từ `/api/practice/progress`.

- [ ] **Step 1: Viết `SignServiceTest` — phải ĐỎ.** Phủ: trả đúng 10 ký hiệu; nhóm thành đúng 4 chủ đề theo FR-008-02; trong mỗi chủ đề sắp theo `display_order`; `hasReferenceClip` là `true` cho đúng 6 mã `chao, xin_loi, tam_biet, bo, me, mu_chu` và `false` cho 4 mã còn lại; `findByCode` với mã lạ trả `Optional.empty()`.
- [ ] **Step 2: Chạy, xác nhận ĐỎ** — `mvn -B test -Dtest=SignServiceTest`.
- [ ] **Step 3: Viết entity, repository, service tối thiểu cho test xanh.**
- [ ] **Step 4: Chạy lại, xác nhận XANH. Commit.**
- [ ] **Step 5: Viết `SignControllerTest`** — phủ AC-01 (không cần JWT vẫn gọi được) và FR-008-30 (mã lạ → 404 đúng khuôn `ErrorResponse`).
- [ ] **Step 6: Chạy ĐỎ → viết controller + DTO → chạy XANH.**
- [ ] **Step 7: Chạy toàn bộ `mvn -B clean test`, commit** — `git commit -m "feat(vocabulary): API danh mục ký hiệu công khai"`.

---

## Đợt 2 — Hai task song song

### Task 8 [sonnet]: Màn luyện tập (P4-3, P4-6)

**Files:**
- Create: `frontend/src/hooks/usePracticeScorer.ts`
- Create: `frontend/src/pages/PracticePage.tsx`, `PracticePage.css`
- Create: `frontend/src/services/modelService.ts`
- Create: `frontend/tests/usePracticeScorer.test.ts`, `frontend/tests/PracticePage.test.tsx`

**Interfaces:**
- Consumes: `useVslWorker().probs` và `WINDOW_SIZE` (T4); `createLandmarkStream`, `createLandmarkers`, `startWebcam`, `stopWebcam`, `FrameSample` từ `@shared/landmarks`; `postAttempt` từ `learningService` (T9 — nếu chưa có, tự khai báo interface rồi T10 nối lại).
- Produces: route `/learn/:code/practice` (T10 đăng ký).

**Yêu cầu phủ:** FR-008-10 (đếm ngược 3s), 11 (ghi đúng 3s), 12 (lấy xác suất theo `labelIndex`, **không** softmax lần hai), 13 (điểm = xác suất × 100 làm tròn), 14 (ngưỡng), 15 (top-1 `idle` → không gửi request), 16, 17 (banner §L-7), 23–24 (model URL từ `/api/model/active`, lỗi thì vô hiệu nút), 25 (từ chối webcam), 26 (không thấy tay → không gửi), 27 (POST lỗi vẫn hiện điểm).

Tương ứng AC-05, AC-06, AC-11, AC-12.

- [ ] **Step 1: Viết `usePracticeScorer.test.ts` — phải ĐỎ.** Tách toàn bộ logic chấm thành hàm thuần để test không cần webcam:

```ts
// hàm thuần cần export từ usePracticeScorer.ts
export function chamDiem(probs: Float32Array, labelIndex: number, topLabel: string):
  { score: number; verdict: 'PASS'|'NEAR'|'FAIL'; khongPhatHien: boolean }
```

Ca kiểm: `probs[1] = 0.82`, `labelIndex = 1` → `score 82`, `PASS`. `probs[1] = 0.55` → `NEAR`. `probs[1] = 0.1` → `FAIL`. `topLabel === 'idle'` → `khongPhatHien = true` bất kể điểm. Làm tròn: `0.825` → `83`, `0.824` → `82`.

- [ ] **Step 2: Chạy ĐỎ → viết `chamDiem` → chạy XANH → commit.**
- [ ] **Step 3: Viết `modelService.ts`** — `getActiveModelUrl(): Promise<string>` gọi `GET /api/model/active`; ném lỗi rõ ràng khi 4xx/5xx hoặc chưa có bản active.
- [ ] **Step 4: Viết `PracticePage.test.tsx`** phủ AC-06, AC-11, AC-12 bằng cách mock `usePracticeScorer` và `modelService`. Lấy `ClipReviewQueue.test.tsx` làm mẫu về cách mock service.
- [ ] **Step 5: Chạy ĐỎ → viết `PracticePage.tsx` → chạy XANH.**
- [ ] **Step 6: `npm test && npm run build && npm run lint` → commit.**

---

### Task 9 [haiku]: Ba màn còn lại (P4-2, P4-5 phía FE)

**Files:**
- Create: `frontend/src/services/learningService.ts`, `signService.ts`
- Modify: `frontend/src/pages/LearnPage.tsx` (đang là stub)
- Create: `frontend/src/pages/SignDetailPage.tsx`, `ProgressPage.tsx` + CSS
- Create: `frontend/src/components/learn/SkeletonCanvas.tsx`
- Create: `frontend/tests/learningService.test.ts`, `LearnPage.test.tsx`, `SignDetailPage.test.tsx`, `ProgressPage.test.tsx`

**Interfaces:**
- Consumes: `GET /api/signs`, `GET /api/signs/{code}` (T7); `GET /api/practice/progress` (T6); `readVslmFile`, `playSkeleton` với `speed` (T5).
- Produces:
  ```ts
  // learningService.ts — T8 dùng postAttempt
  export interface AttemptPayload {
    signCode: string; score: number; predictedLabel: string; confidence: number
  }
  export async function postAttempt(p: AttemptPayload): Promise<AttemptResult>
  export async function getProgress(): Promise<ProgressResponse>
  ```

**Yêu cầu phủ:** FR-008-01…04 (danh sách, 4 chủ đề, badge tiến độ chỉ khi đã đăng nhập), 05–09 (chi tiết, phát lặp, nút 0,5×, chưa có clip, chưa có mô tả), 21 (màn tiến độ).

Tương ứng AC-01, AC-02, AC-03, AC-04, AC-16.

**Ràng buộc:** AC-16 — viết một test khẳng định `postAttempt` chỉ gửi đúng bốn trường `signCode`, `score`, `predictedLabel`, `confidence`, không có toạ độ landmark nào lọt vào payload.

**Ràng buộc nội dung:** khi `descriptionVi` là `null`, hiển thị đúng câu "Chưa có mô tả được người thạo VSL xác minh". **Không** tự sinh mô tả cách thực hiện ký hiệu — đây là nội dung dạy học, sai thì người học mang cái sai đi giao tiếp thật (SRS §L-4).

- [ ] **Step 1: Viết `learningService.test.ts` — phải ĐỎ.** Phủ AC-16 và việc ghép badge tiến độ.
- [ ] **Step 2: Chạy ĐỎ → viết `learningService.ts` + `signService.ts` → chạy XANH → commit.**
- [ ] **Step 3: Viết `LearnPage.test.tsx`** phủ AC-01, AC-02.
- [ ] **Step 4: Chạy ĐỎ → viết `LearnPage.tsx` → chạy XANH → commit.**
- [ ] **Step 5: Viết `SignDetailPage.test.tsx`** phủ AC-03 (nút 0,5× gọi `playSkeleton` với `speed: 0.5`) và AC-04 (mã `them` → hiện "Chưa có video mẫu", không render canvas).
- [ ] **Step 6: Chạy ĐỎ → viết `SkeletonCanvas.tsx` + `SignDetailPage.tsx` → chạy XANH → commit.**
- [ ] **Step 7: Viết `ProgressPage.test.tsx`** phủ FR-008-21 → viết `ProgressPage.tsx` → chạy XANH.
- [ ] **Step 8: `npm test && npm run build && npm run lint` → commit.**

---

## Đợt 3 — Ráp và chốt (người điều phối)

### Task 10: Đăng ký route

**Files:** Modify `frontend/src/App.tsx`

- [ ] **Step 1: Thêm 4 route.** `/learn` và `/learn/:code` **công khai** (FR-008-04). `/learn/:code/practice` và `/learn/progress` bọc `ProtectedRoute`. Lưu ý thứ tự: `/learn/progress` phải đặt **trước** `/learn/:code`, nếu không `progress` bị bắt như một mã ký hiệu.
- [ ] **Step 2: Viết test khẳng định `/learn/progress` không rơi vào `SignDetailPage`.**
- [ ] **Step 3: `npm test && npm run build && npm run lint` → commit.**

### Task 11: Chốt

- [ ] **Step 1: Chạy cả ba bộ test**

```bash
cd backend && JAVA_HOME="/c/Program Files/JetBrains/IntelliJ IDEA 2025.1.1.1/jbr" mvn -B clean test
cd ../frontend && npm test && npm run build && npm run lint
cd .. && py -3 -m pytest ai_pipeline/tests test_pipeline.py test_labels_pipeline.py -q
```

- [ ] **Step 2: Đối chiếu từng AC-01…AC-18 với test thật, ghi lại cái nào chưa phủ.**
- [ ] **Step 3: Cập nhật `TIENDO.html`** — P4-1…P4-5 → `done`; P4-6 → `doing` (nối `/api/model/active` xong nhưng còn chờ mốc m3); P2-2, P2-4 → `done` trở lại vì T4 đã vá hợp đồng.
- [ ] **Step 4: Mở PR, ghi rõ phần đụng lane P2 để Khải review.**

---

## Tự soát kế hoạch

**Phủ spec:** FR-008-P01→T1 · P02→T1 · P03/P04→T2 · P05/P06→T5 · P07/P08→T4 · FR-008-01…04→T7+T9 · 05…09→T9 · 10…17→T8 · 18…20→T6 · 21…22→T6+T9 · 23…24→T8 · 25…27→T8 · 28…32→T6 · §5.1–5.3→T3 · §5.4→T6+T7 · §5.6→T2.

**Trạng thái mốc:** P4-6 kết thúc ở `doing`, không phải `done` — phần nối `/api/model/active` xong nhưng số đo thật còn chờ mốc m3. Ghi đúng như vậy, không tô hồng.

**Rủi ro đã biết còn lại:** model hiện chỉ train 4 lớp, nên điểm luyện tập của 6 ký hiệu còn lại vô nghĩa cho tới m3 (spec L-008-2). Kế hoạch này không giải quyết được và không giả vờ giải quyết.

