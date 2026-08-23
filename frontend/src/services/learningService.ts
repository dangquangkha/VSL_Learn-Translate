import apiClient from './apiClient'

// EARS[FR-008-01..04, FR-008-16, FR-008-21, spec 008 §5.4]
//
// Ranh giới mạng của chế độ Học. TOÀN BỘ giao tiếp với backend của chế độ này
// đi qua file này — không component nào được gọi thẳng apiClient.
//
// NFR-008-01 / SRS NFR-S03: landmark và khung hình webcam KHÔNG BAO GIỜ rời
// khỏi máy người dùng. Điểm số được tính hoàn toàn ở client rồi mới gửi lên.
// Vì vậy `postAttempt` chỉ nhận đúng bốn trường vô hại dưới đây và cố tình
// KHÔNG có tham số nào mang toạ độ. Xem test learningService.test.ts.

// ---------------------------------------------------------------------------
// Danh mục ký hiệu — công khai, KHÔNG kèm tiến độ người học
// ---------------------------------------------------------------------------

export interface SignSummary {
  code: string
  labelIndex: number
  displayNameVi: string
  hasReferenceClip: boolean
  dictionarySource: string
}

export interface TopicGroup {
  topic: string
  signs: SignSummary[]
}

export interface SignDetail {
  code: string
  labelIndex: number
  displayNameVi: string
  topic: string
  /** null cho tới khi người thạo VSL xác minh — KHÔNG sinh bằng máy (SRS §L-4). */
  descriptionVi: string | null
  /** null nếu ký hiệu chưa được quay. */
  referenceClipPath: string | null
  dictionarySource: string
}

/** GET /api/signs — công khai, gọi được khi chưa đăng nhập. */
export async function getSigns(): Promise<TopicGroup[]> {
  const { data } = await apiClient.get<{ topics: TopicGroup[] }>('/api/signs')
  return data.topics
}

/** GET /api/signs/{code} — công khai. Ném lỗi khi mã không tồn tại (404). */
export async function getSignDetail(code: string): Promise<SignDetail> {
  const { data } = await apiClient.get<SignDetail>(
    `/api/signs/${encodeURIComponent(code)}`,
  )
  return data
}

// ---------------------------------------------------------------------------
// Luyện tập và tiến độ — cần JWT
// ---------------------------------------------------------------------------

export type Verdict = 'PASS' | 'NEAR' | 'FAIL'

/**
 * Bốn trường duy nhất được phép rời khỏi trình duyệt sau một lượt luyện.
 * Đừng thêm trường nào mang landmark vào đây.
 */
export interface AttemptPayload {
  signCode: string
  /** 0..100, đã làm tròn. Backend từ chối ngoài khoảng này bằng HTTP 400. */
  score: number
  predictedLabel: string
  confidence: number
}

export interface AttemptResult {
  score: number
  verdict: Verdict
  leitnerBox: number
  dueAt: string
}

export interface SignProgress {
  code: string
  leitnerBox: number
  dueAt: string
  lastScore: number
  totalAttempts: number
  passedAttempts: number
  isDue: boolean
}

export interface RecentAttempt {
  code: string
  score: number
  verdict: Verdict
  createdAt: string
}

export interface ProgressResponse {
  streakDays: number
  perSign: SignProgress[]
  recentAttempts: RecentAttempt[]
}

/**
 * POST /api/practice/attempts — ghi nhận một lượt luyện.
 *
 * Backend tự tính lại `verdict` từ `score` và tự lấy danh tính từ JWT, nên
 * đừng gửi kèm `verdict` hay `userId`: chúng sẽ bị bỏ qua (FR-008-29, -31).
 */
export async function postAttempt(payload: AttemptPayload): Promise<AttemptResult> {
  const { data } = await apiClient.post<AttemptResult>('/api/practice/attempts', {
    signCode: payload.signCode,
    score: payload.score,
    predictedLabel: payload.predictedLabel,
    confidence: payload.confidence,
  })
  return data
}

/** GET /api/practice/progress — tiến độ của chính người đang đăng nhập. */
export async function getProgress(): Promise<ProgressResponse> {
  const { data } = await apiClient.get<ProgressResponse>('/api/practice/progress')
  return data
}

// ---------------------------------------------------------------------------
// Ghép danh mục với tiến độ — làm ở client, backend không trộn hai thứ này
// ---------------------------------------------------------------------------

export type TrangThaiHoc =
  | { loai: 'chua-hoc' }
  | { loai: 'dang-hoc'; bac: number }
  | { loai: 'toi-han'; bac: number }

/**
 * Suy ra badge tiến độ cho một ký hiệu.
 *
 * `GET /api/signs` cố ý không trả tiến độ (nó công khai, không đọc JWT), nên
 * việc ghép nằm ở đây. Khách chưa đăng nhập truyền `progress = null` và mọi
 * ký hiệu đều ra 'chua-hoc' — người gọi tự quyết định có hiện badge hay không
 * (FR-008-04).
 */
export function trangThaiCuaKyHieu(
  code: string,
  progress: SignProgress[] | null,
): TrangThaiHoc {
  const banGhi = progress?.find((p) => p.code === code)
  if (!banGhi) return { loai: 'chua-hoc' }
  if (banGhi.isDue) return { loai: 'toi-han', bac: banGhi.leitnerBox }
  return { loai: 'dang-hoc', bac: banGhi.leitnerBox }
}
