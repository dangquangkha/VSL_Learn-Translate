// Types for landmark data shared between frontend and workers
// EARS[FR-A02] — Worker ↔ Main thread message protocol
//
// Hợp đồng ONNX THẬT là 3 tensor (FR-008-P07, nguồn sự thật:
// ai_pipeline/models/vsl_classifier_v2.py + ai_pipeline/export/export_onnx.py):
//   landmarks  float32 [1, 60, 75, 4]
//   mask       float32 [1, 60, 3]
//   timestamps float32 [1, 60]
//   logits (output) float32 [1, 51]
//
// `FrameSample` từ `@shared/landmarks` đã khớp sẵn: points là Float32Array
// dài 300 = 75 điểm x 4 giá trị, mask 3 kênh, timestampSec tính bằng giây.
// Vì vậy dùng thẳng FrameSample — không tự chế kiểu frame riêng cho frontend.
export type { FrameSample, FrameMask } from '@shared/landmarks'
import type { FrameSample } from '@shared/landmarks'

/**
 * Số khung model nhận vào một lần suy luận. Khai ở ĐÂY và chỉ ở đây; mọi nơi
 * cần con số này phải import, không viết lại 60.
 *
 * Trước spec 008, hằng số này bị chép rời ở ba chỗ với hai giá trị khác nhau
 * (32 trong worker và sliding window, 60 trong bình luận) — đó chính là cách
 * frontend trôi khỏi hợp đồng ONNX mà không ai phát hiện.
 */
export const NUM_FRAMES_IN = 60

/** Message protocol Worker ↔ Main thread */
export type WorkerInMessage =
  | { type: 'INIT'; modelUrl: string }
  | { type: 'INFER'; frames: FrameSample[] }  // đúng 60 khung đã được sliding window cắt ra
  | { type: 'RESET' }

export type WorkerOutMessage =
  | { type: 'READY'; labelHash: string }
  | { type: 'RESULT'; probs: Float32Array; topLabel: string; confidence: number }
  | { type: 'ERROR'; message: string }
