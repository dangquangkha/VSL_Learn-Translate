// Bộ sinh 20 mẫu chuẩn cho Golden Contract Test T-02.
//
// Đây là bản cài lại của `ai_pipeline/tests/golden_samples.py`. Hai bên PHẢI
// sinh ra byte float32 giống hệt nhau — nếu lệch, phép so sánh PyTorch ↔
// onnxruntime-web trở nên vô nghĩa. Sửa một bên thì phải sửa bên kia.
//
// Dùng LCG tự viết thay vì Math.random vì không bộ sinh có sẵn nào của Python
// và JavaScript cho ra cùng một dãy số. LCG chỉ dùng số học số nguyên 32 bit
// nên tái lập được ở mọi ngôn ngữ.

export const NUM_FRAMES_IN = 60
export const NUM_POINTS_RAW = 75
export const VALUES_PER_POINT = 4
export const NUM_MASK_CH = 3

export const SO_MAU = 20
const SEED_GOC = 20260824

const LCG_A = 1664525
const LCG_C = 1013904223
const LCG_M = 2 ** 32

/** LCG 32 bit. Mỗi lần gọi trả một số trong [-1, 1). */
class BoSinh {
  private trangThai: number

  constructor(seed: number) {
    this.trangThai = seed % LCG_M
  }

  keTiep(): number {
    // Nhân trong miền số nguyên an toàn của JS: 1664525 × (2^32-1) ≈ 7,1e15,
    // vẫn dưới Number.MAX_SAFE_INTEGER (9,007e15) nên không mất chính xác.
    this.trangThai = (LCG_A * this.trangThai + LCG_C) % LCG_M
    return (this.trangThai / LCG_M) * 2 - 1
  }
}

export interface MauChuan {
  landmarks: Float32Array
  mask: Float32Array
  timestamps: Float32Array
}

/** Dựng mẫu thứ `chiSo` (0-based). Tất định theo SEED_GOC + chiSo. */
export function dungMau(chiSo: number): MauChuan {
  const g = new BoSinh(SEED_GOC + chiSo)

  const landmarks = new Float32Array(NUM_FRAMES_IN * NUM_POINTS_RAW * VALUES_PER_POINT)
  for (let i = 0; i < landmarks.length; i++) {
    landmarks[i] = g.keTiep()
  }

  // Mask 0/1: ~90% khung thấy đủ ba nhóm điểm, phần còn lại khuyết.
  const mask = new Float32Array(NUM_FRAMES_IN * NUM_MASK_CH)
  for (let i = 0; i < mask.length; i++) {
    mask[i] = g.keTiep() < 0.8 ? 1 : 0
  }

  // Timestamps tăng dần ~1/30 giây mỗi khung, có dao động nhỏ như webcam thật.
  const timestamps = new Float32Array(NUM_FRAMES_IN)
  let t = 0
  for (let i = 0; i < NUM_FRAMES_IN; i++) {
    timestamps[i] = t
    t += 1 / 30 + g.keTiep() * 0.002
  }

  return { landmarks, mask, timestamps }
}
