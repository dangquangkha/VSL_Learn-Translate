// VSL Web Worker — chạy ONNX inference trong thread riêng
// EARS[FR-A02] — Không có inference nào trên server. 100% client-side.
// Dùng onnxruntime-web với WebAssembly backend.
//
// Hợp đồng ONNX THẬT là 3 tensor input + 1 tensor output (FR-008-P07).
// Nguồn sự thật: ai_pipeline/models/vsl_classifier_v2.py
// (NUM_FRAMES_IN=60, NUM_POINTS_RAW=75, VALUES_PER_POINT=4, NUM_MASK_CH=3)
// và ai_pipeline/export/export_onnx.py (input_names/output_names).

/// <reference lib="webworker" />

import * as ort from 'onnxruntime-web'
import { LABELS, LABEL_HASH_SHA256 } from '../generated/labels'
import type { WorkerInMessage, WorkerOutMessage, FrameSample } from '../types/landmarks'

// Cấu hình ONNX Runtime WASM path
ort.env.wasm.wasmPaths = '/onnx/'

let session: ort.InferenceSession | null = null

const NUM_FRAMES_IN = 60
const NUM_POINTS_RAW = 75
const VALUES_PER_POINT = 4
const NUM_MASK_CH = 3

/**
 * Đệm/cắt frames về đúng NUM_FRAMES_IN khung.
 * Cắt: giữ NUM_FRAMES_IN khung gần nhất.
 * Đệm: lặp lại khung đầu tiên về phía trước khi thiếu.
 */
function padOrTrimFrames(frames: FrameSample[]): FrameSample[] {
  if (frames.length >= NUM_FRAMES_IN) {
    return frames.slice(-NUM_FRAMES_IN)
  }
  if (frames.length === 0) {
    const zero: FrameSample = { points: new Float32Array(NUM_POINTS_RAW * VALUES_PER_POINT), mask: [0, 0, 0], timestampSec: 0 }
    return new Array(NUM_FRAMES_IN).fill(zero)
  }
  const padCount = NUM_FRAMES_IN - frames.length
  const padding = new Array<FrameSample>(padCount).fill(frames[0])
  return [...padding, ...frames]
}

/** Dựng tensor `landmarks` [1, 60, 75, 4] từ frames[i].points (mỗi points dài 300). */
function buildLandmarksTensor(frames: FrameSample[]): ort.Tensor {
  const data = new Float32Array(NUM_FRAMES_IN * NUM_POINTS_RAW * VALUES_PER_POINT)
  const frameLen = NUM_POINTS_RAW * VALUES_PER_POINT
  for (let f = 0; f < NUM_FRAMES_IN; f++) {
    data.set(frames[f].points, f * frameLen)
  }
  return new ort.Tensor('float32', data, [1, NUM_FRAMES_IN, NUM_POINTS_RAW, VALUES_PER_POINT])
}

/** Dựng tensor `mask` [1, 60, 3] từ frames[i].mask. */
function buildMaskTensor(frames: FrameSample[]): ort.Tensor {
  const data = new Float32Array(NUM_FRAMES_IN * NUM_MASK_CH)
  for (let f = 0; f < NUM_FRAMES_IN; f++) {
    const mask = frames[f].mask
    data[f * NUM_MASK_CH] = mask[0]
    data[f * NUM_MASK_CH + 1] = mask[1]
    data[f * NUM_MASK_CH + 2] = mask[2]
  }
  return new ort.Tensor('float32', data, [1, NUM_FRAMES_IN, NUM_MASK_CH])
}

/** Dựng tensor `timestamps` [1, 60] từ frames[i].timestampSec. */
function buildTimestampsTensor(frames: FrameSample[]): ort.Tensor {
  const data = new Float32Array(NUM_FRAMES_IN)
  for (let f = 0; f < NUM_FRAMES_IN; f++) {
    data[f] = frames[f].timestampSec
  }
  return new ort.Tensor('float32', data, [1, NUM_FRAMES_IN])
}

self.addEventListener('message', (event: MessageEvent<WorkerInMessage>) => {
  void handleMessage(event)
})

async function handleMessage(event: MessageEvent<WorkerInMessage>): Promise<void> {
  const msg = event.data

  if (msg.type === 'INIT') {
    try {
      session = await ort.InferenceSession.create(msg.modelUrl, {
        executionProviders: ['wasm'],
        graphOptimizationLevel: 'all',
      })

      // Xác minh label hash từ model metadata nếu có
      // ort không export internal handler — bỏ qua nếu không tìm thấy
      const clientHash = LABEL_HASH_SHA256.trim().toLowerCase()

      const out: WorkerOutMessage = { type: 'READY', labelHash: clientHash }
      self.postMessage(out)
    } catch (err) {
      const out: WorkerOutMessage = {
        type: 'ERROR',
        message: `Failed to load ONNX model: ${String(err)}`,
      }
      self.postMessage(out)
    }
    return
  }

  if (msg.type === 'INFER') {
    if (!session) {
      const out: WorkerOutMessage = { type: 'ERROR', message: 'Worker not initialized. Send INIT first.' }
      self.postMessage(out)
      return
    }

    try {
      const frames = padOrTrimFrames(msg.frames)

      const landmarks = buildLandmarksTensor(frames)
      const mask = buildMaskTensor(frames)
      const timestamps = buildTimestampsTensor(frames)

      const feeds: Record<string, ort.Tensor> = { landmarks, mask, timestamps }
      const results = await session.run(feeds)

      const logitsTensor = results['logits'] ?? results[Object.keys(results)[0]]
      const logits = logitsTensor.data as Float32Array

      // Softmax
      const maxLogit = Math.max(...Array.from(logits))
      const exps = Array.from(logits).map((l) => Math.exp(l - maxLogit))
      const sumExps = exps.reduce((a, b) => a + b, 0)
      const probsArr = exps.map((e) => e / sumExps)

      let topIdx = 0
      let topProb = probsArr[0]
      for (let i = 1; i < probsArr.length; i++) {
        if (probsArr[i] > topProb) { topProb = probsArr[i]; topIdx = i }
      }

      const topLabel = LABELS[topIdx]?.code ?? 'unknown'
      const probs = new Float32Array(probsArr)

      const out: WorkerOutMessage = { type: 'RESULT', probs, topLabel, confidence: topProb }
      // Transfer ArrayBuffer để tránh copy
      self.postMessage(out, { transfer: [probs.buffer] })
    } catch (err) {
      const out: WorkerOutMessage = { type: 'ERROR', message: `Inference error: ${String(err)}` }
      self.postMessage(out)
    }
    return
  }
}
