import { describe, it, expect } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { readVslmFile } from '@shared/landmarks'

/**
 * Đọc SÁU clip mẫu thật do recorder-lite ghi ra, không phải dữ liệu tự sinh.
 *
 * vslmReader.test.ts đã phủ round-trip buildVslmFile → readVslmFile, nhưng
 * round-trip chỉ chứng minh hàm đọc khớp với hàm ghi trong cùng một lần chạy.
 * Nó không chứng minh hàm đọc xử lý được file thật: header thật có thêm các
 * trường (point_layout, values_per_point, fps_avg, recorder_version...) và
 * được ghi bởi bản recorder khác. Đây là những file chế độ Học sẽ thực sự nạp.
 */

const MA_CO_CLIP = ['chao', 'xin_loi', 'tam_biet', 'bo', 'me', 'mu_chu'] as const

// labels.json — dùng để chốt label_index trong header khớp nguồn sự thật.
const LABEL_INDEX: Record<string, number> = {
  chao: 1,
  xin_loi: 3,
  tam_biet: 4,
  bo: 22,
  me: 23,
  mu_chu: 43,
}

function docClip(ma: string): ArrayBuffer {
  const duongDan = resolve(__dirname, '../public/reference', `${ma}.vslm`)
  const buf = readFileSync(duongDan)
  return buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength) as ArrayBuffer
}

describe('readVslmFile trên clip mẫu thật', () => {
  it.each(MA_CO_CLIP)('đọc được %s.vslm', (ma) => {
    const doc = readVslmFile(docClip(ma))

    expect(doc.header.format).toBe('vslm')
    expect(doc.header.sign_code).toBe(ma)
    expect(doc.header.label_index).toBe(LABEL_INDEX[ma])

    // Số khung đọc ra phải khớp header, và phải là clip có thực chứ không rỗng.
    expect(doc.frames).toHaveLength(doc.header.frame_count)
    expect(doc.frames.length).toBeGreaterThan(20)

    // Mỗi khung đúng bố cục 75 điểm x 4 giá trị = 300 số.
    for (const khung of doc.frames) {
      expect(khung.points).toHaveLength(300)
      expect(khung.mask).toHaveLength(3)
    }
  })

  it('timestampSec tăng dần và bắt đầu gần 0', () => {
    const doc = readVslmFile(docClip('chao'))

    // Recorder đặt mốc t0 ở khung đầu nên giá trị này rất nhỏ nhưng KHÔNG
    // đúng bằng 0 (đo thực tế: 0,001s). Chỉ cần khẳng định nó gần 0, đủ để
    // bắt trường hợp đọc lệch byte làm timestamp ra số lớn.
    expect(doc.frames[0].timestampSec).toBeLessThan(0.1)
    expect(doc.frames[0].timestampSec).toBeGreaterThanOrEqual(0)
    for (let i = 1; i < doc.frames.length; i++) {
      expect(doc.frames[i].timestampSec).toBeGreaterThanOrEqual(
        doc.frames[i - 1].timestampSec,
      )
    }
  })

  it('toạ độ nằm trong khoảng hợp lý, không phải rác', () => {
    const doc = readVslmFile(docClip('chao'))

    // MediaPipe trả toạ độ chuẩn hoá; z và visibility có thể ra ngoài [0,1]
    // nhưng không được là NaN hay vô cực — đó là dấu hiệu đọc lệch byte.
    let soHuuHan = 0
    for (const khung of doc.frames) {
      for (const gt of khung.points) {
        expect(Number.isFinite(gt)).toBe(true)
        if (Math.abs(gt) < 10) soHuuHan++
      }
    }
    // Phần lớn giá trị phải nằm trong biên độ nhỏ; nếu đọc lệch byte thì
    // Float32 sẽ ra những số khổng lồ hoặc cực nhỏ.
    const tong = doc.frames.length * 300
    expect(soHuuHan / tong).toBeGreaterThan(0.95)
  })

  it('mask chỉ chứa 0 hoặc 1', () => {
    for (const ma of MA_CO_CLIP) {
      const doc = readVslmFile(docClip(ma))
      for (const khung of doc.frames) {
        for (const kenh of khung.mask) {
          expect([0, 1]).toContain(kenh)
        }
      }
    }
  })
})
