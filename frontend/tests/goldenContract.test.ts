import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, it, expect, beforeAll } from 'vitest'
import * as ort from 'onnxruntime-web'
import { dungMau, SO_MAU, NUM_FRAMES_IN, NUM_POINTS_RAW, VALUES_PER_POINT, NUM_MASK_CH } from './goldenSamples'

// EARS[T-02, P1-10, AC-17] — Golden Contract Test, chặng 2.
//
// Hiến chương §102–103: sai lệch logits giữa PyTorch và onnxruntime-web trên
// 20 mẫu chuẩn phải < 1e-3, vượt ngưỡng là chặn phát hành.
//
// Chặng 1 (PyTorch ↔ onnxruntime Python) nằm ở
// ai_pipeline/tests/test_golden_contract_t02.py. File này lo chặng còn lại và
// là lần đầu đường suy luận phía trình duyệt được chạy THẬT: nạp đúng file
// .onnx mà ứng dụng phục vụ, bằng đúng runtime mà trình duyệt dùng.
//
// LƯU Ý: model hiện là model GIẢ (trọng số sinh từ seed). Test này kiểm hợp
// đồng số học giữa hai runtime, KHÔNG kiểm độ chính xác nhận dạng — cái đó chờ
// model thật ở P1-9. Khi thay .onnx, chạy lại
// `py -3 -m ai_pipeline.tests.make_golden_fixture` rồi chạy lại test này.

const DUONG_ONNX = resolve(__dirname, '../public/models/vsl_model.onnx')
const DUONG_FIXTURE = resolve(__dirname, '../../ai_pipeline/tests/fixtures/golden_v2.json')

const NGUONG = 1e-3
const NUM_CLASSES = 51

interface BanGhiMau {
  chi_so: number
  bam_landmarks: number
  bam_mask: number
  bam_timestamps: number
  logits: number[]
}

interface FixtureVang {
  weight_seed: number
  interface_version: string
  so_mau: number
  mau: BanGhiMau[]
}

/** FNV-1a 32 bit trên byte float32 — phải khớp bản Python trong make_golden_fixture.py. */
function bamFnv1a(mang: Float32Array): number {
  const byte = new Uint8Array(mang.buffer, mang.byteOffset, mang.byteLength)
  let h = 0x811c9dc5
  for (let i = 0; i < byte.length; i++) {
    h ^= byte[i]
    // Math.imul giữ phép nhân trong 32 bit; >>> 0 đưa về không dấu.
    h = Math.imul(h, 0x01000193) >>> 0
  }
  return h >>> 0
}

describe('Golden Contract T-02 — PyTorch ↔ onnxruntime-web', () => {
  let fixture: FixtureVang
  let phien: ort.InferenceSession

  beforeAll(async () => {
    fixture = JSON.parse(readFileSync(DUONG_FIXTURE, 'utf-8')) as FixtureVang
    const buf = readFileSync(DUONG_ONNX)
    phien = await ort.InferenceSession.create(
      new Uint8Array(buf.buffer, buf.byteOffset, buf.byteLength),
    )
  }, 120_000)

  it('nạp đúng file .onnx ứng dụng phục vụ, với hợp đồng 3 tensor', () => {
    expect(phien.inputNames.sort()).toEqual(['landmarks', 'mask', 'timestamps'])
    expect(phien.outputNames).toContain('logits')
    expect(fixture.so_mau).toBe(SO_MAU)
  })

  it('bộ sinh mẫu phía JS khớp bộ sinh phía Python', () => {
    // Chốt trước khi so logits. Thiếu bước này, một thay đổi trong bộ sinh mẫu
    // sẽ hiện ra dưới dạng "hai runtime lệch nhau" và dẫn người đọc đi sai hướng.
    for (const banGhi of fixture.mau) {
      const m = dungMau(banGhi.chi_so)
      expect(bamFnv1a(m.landmarks), `mẫu ${banGhi.chi_so}: landmarks lệch`).toBe(
        banGhi.bam_landmarks,
      )
      expect(bamFnv1a(m.mask), `mẫu ${banGhi.chi_so}: mask lệch`).toBe(banGhi.bam_mask)
      expect(bamFnv1a(m.timestamps), `mẫu ${banGhi.chi_so}: timestamps lệch`).toBe(
        banGhi.bam_timestamps,
      )
    }
  })

  it(`sai lệch logits trên ${SO_MAU} mẫu chuẩn < 1e-3`, async () => {
    let saiLechLonNhat = 0
    let mauTeNhat = -1

    for (const banGhi of fixture.mau) {
      const m = dungMau(banGhi.chi_so)
      const ra = await phien.run({
        landmarks: new ort.Tensor('float32', m.landmarks, [
          1,
          NUM_FRAMES_IN,
          NUM_POINTS_RAW,
          VALUES_PER_POINT,
        ]),
        mask: new ort.Tensor('float32', m.mask, [1, NUM_FRAMES_IN, NUM_MASK_CH]),
        timestamps: new ort.Tensor('float32', m.timestamps, [1, NUM_FRAMES_IN]),
      })

      const logits = ra.logits.data as Float32Array
      expect(logits.length).toBe(NUM_CLASSES)

      for (let k = 0; k < NUM_CLASSES; k++) {
        const lech = Math.abs(logits[k] - banGhi.logits[k])
        if (lech > saiLechLonNhat) {
          saiLechLonNhat = lech
          mauTeNhat = banGhi.chi_so
        }
      }
    }

    // In ra bien do that su, khong chi dat/khong dat: hien chuong quan tam
    // ca khoang cach toi nguong, va con so nay la thu bao ta biet khi nao
    // model that lam ket qua xau di.
    console.log(
      `  T-02: sai lech logits lon nhat = ${saiLechLonNhat.toExponential(3)} ` +
        `(nguong ${NGUONG.toExponential(0)}) tren ${SO_MAU} mau`,
    )

    expect(
      saiLechLonNhat,
      `Sai lệch ${saiLechLonNhat.toExponential(3)} ở mẫu ${mauTeNhat}. ` +
        'Đây là điều kiện chặn phát hành (hiến chương §103).',
    ).toBeLessThan(NGUONG)
  }, 120_000)

  it('softmax trên 51 lớp có tổng xấp xỉ 1 (AC-17)', async () => {
    const m = dungMau(0)
    const ra = await phien.run({
      landmarks: new ort.Tensor('float32', m.landmarks, [
        1,
        NUM_FRAMES_IN,
        NUM_POINTS_RAW,
        VALUES_PER_POINT,
      ]),
      mask: new ort.Tensor('float32', m.mask, [1, NUM_FRAMES_IN, NUM_MASK_CH]),
      timestamps: new ort.Tensor('float32', m.timestamps, [1, NUM_FRAMES_IN]),
    })

    const logits = ra.logits.data as Float32Array
    const lonNhat = Math.max(...logits)
    const luyThua = Array.from(logits, (v) => Math.exp(v - lonNhat))
    const tong = luyThua.reduce((a, b) => a + b, 0)
    const xacSuat = luyThua.map((v) => v / tong)

    expect(xacSuat.length).toBe(NUM_CLASSES)
    expect(xacSuat.reduce((a, b) => a + b, 0)).toBeCloseTo(1, 4)
    expect(Math.min(...xacSuat)).toBeGreaterThanOrEqual(0)
  }, 120_000)
})
