import { describe, it, expect } from "vitest";
import {
  buildVslmFile,
  readVslmFile,
  chiSoKhungTaiThoiDiem,
  type FrameSample,
} from "@shared/landmarks";

describe("vslmReader - round-trip", () => {
  it("should read back what was written", async () => {
    // Tạo test data với 3 khung
    const frames: FrameSample[] = [
      {
        points: new Float32Array(300),
        mask: [1, 1, 1],
        timestampSec: 0,
      },
      {
        points: new Float32Array(300),
        mask: [1, 0, 1],
        timestampSec: 0.033,
      },
      {
        points: new Float32Array(300),
        mask: [0, 1, 1],
        timestampSec: 0.066,
      },
    ];

    // Điền dữ liệu vào points (các giá trị arbitrary)
    frames[0].points[0] = 0.5;
    frames[0].points[1] = 0.6;
    frames[1].points[50] = 0.1;
    frames[2].points[299] = 0.9;

    // Ghi file
    const vslmFile = buildVslmFile({
      participantCode: "PART001",
      signCode: "HELLO",
      labelIndex: 5,
      frames,
      durationMs: 66,
      fpsAvg: 30,
      videoWidth: 1280,
      videoHeight: 720,
      recordedAt: "2026-08-24T10:00:00.000Z",
      recorderVersion: "lite-1",
    });

    // Chuyển Blob thành ArrayBuffer
    const buffer = await new Promise<ArrayBuffer>((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => {
        resolve(reader.result as ArrayBuffer);
      };
      reader.onerror = () => {
        reject(reader.error);
      };
      reader.readAsArrayBuffer(vslmFile.blob);
    });
    expect(buffer).toBeDefined();

    // Đọc lại
    const result = readVslmFile(buffer);

    // Kiểm tra header
    expect(result.header.format).toBe("vslm");
    expect(result.header.version).toBe(1);
    expect(result.header.participant_code).toBe("PART001");
    expect(result.header.sign_code).toBe("HELLO");
    expect(result.header.label_index).toBe(5);
    expect(result.header.frame_count).toBe(3);
    expect(result.header.recorder_version).toBe("lite-1");

    // Kiểm tra frames
    expect(result.frames).toHaveLength(3);

    // Khung 0
    expect(result.frames[0].points[0]).toBeCloseTo(0.5, 5);
    expect(result.frames[0].points[1]).toBeCloseTo(0.6, 5);
    expect(result.frames[0].mask).toEqual([1, 1, 1]);
    expect(result.frames[0].timestampSec).toBeCloseTo(0, 5);

    // Khung 1
    expect(result.frames[1].points[50]).toBeCloseTo(0.1, 5);
    expect(result.frames[1].mask).toEqual([1, 0, 1]);
    expect(result.frames[1].timestampSec).toBeCloseTo(0.033, 5);

    // Khung 2
    expect(result.frames[2].points[299]).toBeCloseTo(0.9, 5);
    expect(result.frames[2].mask).toEqual([0, 1, 1]);
    expect(result.frames[2].timestampSec).toBeCloseTo(0.066, 5);
  });

  it("should throw error if buffer header format is not 'vslm'", () => {
    // Tạo buffer với header JSON không hợp lệ (format khác)
    const header = { format: "invalid", version: 1 };
    const headerJson = JSON.stringify(header);
    const headerBytes = new TextEncoder().encode(headerJson);
    const buffer = new ArrayBuffer(4 + headerBytes.length);
    const view = new DataView(buffer);

    view.setUint32(0, headerBytes.length, true);
    new Uint8Array(buffer, 4, headerBytes.length).set(headerBytes);

    expect(() => readVslmFile(buffer)).toThrow(/vslm/);
  });

  it("should throw error if buffer is truncated", () => {
    // Tạo buffer quá ngắn
    const buffer = new ArrayBuffer(2);
    expect(() => readVslmFile(buffer)).toThrow(/vslm/);
  });
});

describe("chiSoKhungTaiThoiDiem", () => {
  it("should return correct frame index at given elapsed time", () => {
    const frames: FrameSample[] = [
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.033 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.066 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.1 },
    ];

    // Kiểm tra ở các vị trí khác nhau (lưu ý: thoiLuong = 0.1)
    // Tránh test tại elapsed = thoiLuong vì modulo sẽ wrap lại
    expect(chiSoKhungTaiThoiDiem(frames, 0, 1)).toBe(0);
    expect(chiSoKhungTaiThoiDiem(frames, 0.03, 1)).toBe(0);
    expect(chiSoKhungTaiThoiDiem(frames, 0.033, 1)).toBe(1);
    expect(chiSoKhungTaiThoiDiem(frames, 0.066, 1)).toBe(2);
    expect(chiSoKhungTaiThoiDiem(frames, 0.099, 1)).toBe(2); // Just before khung cuối
    // Khi elapsed >= thoiLuong, video sẽ wrap lại từ đầu (modulo)
    expect(chiSoKhungTaiThoiDiem(frames, 0.101, 1)).toBe(0); // Wrap: 0.101 % 0.1 = 0.001
    expect(chiSoKhungTaiThoiDiem(frames, 0.134, 1)).toBe(1);
  });

  it("should apply speed multiplier correctly", () => {
    const frames: FrameSample[] = [
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.033 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.066 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.099 },
    ];

    // Speed 0.5 sẽ làm thời gian trôi chậm đi nửa
    // elapsed=0.066 với speed=0.5 -> mà chúng ta xem như elapsed=0.033
    expect(chiSoKhungTaiThoiDiem(frames, 0.066, 0.5)).toBe(1); // ~0.033 tương ứng khung 1
    expect(chiSoKhungTaiThoiDiem(frames, 0.132, 0.5)).toBe(2); // ~0.066 tương ứng khung 2
  });

  it("should handle invalid speed values", () => {
    const frames: FrameSample[] = [
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0 },
      { points: new Float32Array(300), mask: [1, 1, 1], timestampSec: 0.033 },
    ];

    // Speed <= 0 hoặc không phải số hữu hạn sẽ coi như 1
    // thoiLuong = 0.033
    expect(chiSoKhungTaiThoiDiem(frames, 0.033, 0)).toBe(0); // Coi như speed=1, 0.033 % 0.033 = 0
    expect(chiSoKhungTaiThoiDiem(frames, 0.033, -1)).toBe(0);
    expect(chiSoKhungTaiThoiDiem(frames, 0.033, NaN)).toBe(0);
    expect(chiSoKhungTaiThoiDiem(frames, 0.033, Infinity)).toBe(0);
  });
});
