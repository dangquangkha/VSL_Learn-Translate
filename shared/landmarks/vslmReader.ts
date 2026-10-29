/**
 * Đọc file .vslm nhị phân theo spec định dạng (specs/010-p1-foundation/spec.md §3).
 * Đối xứng với vslmWriter.ts.
 *
 * Định dạng:
 *   [uint32 LE headerLen][header JSON UTF-8]
 *   [float32 LE landmarks F*75*4][float32 LE timestamps F][uint8 mask F*3]
 */
import {
  POINTS_PER_FRAME,
  VALUES_PER_POINT,
  type FrameSample,
  type VslmHeader,
  type FrameMask,
} from "./types";

export interface VslmReadResult {
  header: VslmHeader;
  frames: FrameSample[];
}

export function readVslmFile(buffer: ArrayBuffer): VslmReadResult {
  if (buffer.byteLength < 4) {
    throw new Error("vslm file quá ngắn - không thể đọc header length");
  }

  const view = new DataView(buffer);
  let offset = 0;

  // Đọc headerLen
  const headerLen = view.getUint32(offset, true);
  offset += 4;

  // Kiểm tra buffer có đủ dung lượng cho header không
  if (buffer.byteLength < 4 + headerLen) {
    throw new Error(
      "vslm file quá ngắn - không thể đọc toàn bộ header JSON"
    );
  }

  // Đọc header JSON
  const headerBytes = new Uint8Array(buffer, offset, headerLen);
  const headerJson = new TextDecoder().decode(headerBytes);
  offset += headerLen;

  let header: VslmHeader;
  try {
    header = JSON.parse(headerJson) as VslmHeader;
  } catch (e) {
    throw new Error(`vslm file header không phải JSON hợp lệ: ${e}`);
  }

  // Kiểm tra format
  if (header.format !== "vslm") {
    throw new Error(
      `vslm file format không hợp lệ: "${header.format}" (ký vọng "vslm")`
    );
  }

  const frameCount = header.frame_count;
  const landmarksBytes = frameCount * POINTS_PER_FRAME * VALUES_PER_POINT * 4;
  const timestampsBytes = frameCount * 4;
  const maskBytes = frameCount * 3;

  // Kiểm tra buffer có đủ dung lượng cho tất cả data không
  const expectedTotal = 4 + headerLen + landmarksBytes + timestampsBytes + maskBytes;
  if (buffer.byteLength < expectedTotal) {
    throw new Error(
      `vslm file quá ngắn - ký vọng ${expectedTotal} bytes nhưng chỉ có ${buffer.byteLength}`
    );
  }

  const frames: FrameSample[] = [];

  // Đọc landmarks
  const points: Float32Array[] = [];
  for (let i = 0; i < frameCount; i++) {
    const framePoints = new Float32Array(POINTS_PER_FRAME * VALUES_PER_POINT);
    for (let j = 0; j < POINTS_PER_FRAME * VALUES_PER_POINT; j++) {
      framePoints[j] = view.getFloat32(offset, true);
      offset += 4;
    }
    points.push(framePoints);
  }

  // Đọc timestamps
  const timestamps: number[] = [];
  for (let i = 0; i < frameCount; i++) {
    timestamps.push(view.getFloat32(offset, true));
    offset += 4;
  }

  // Đọc mask
  const masks: FrameMask[] = [];
  for (let i = 0; i < frameCount; i++) {
    const mask: FrameMask = [
      view.getUint8(offset),
      view.getUint8(offset + 1),
      view.getUint8(offset + 2),
    ];
    masks.push(mask);
    offset += 3;
  }

  // Ghép lại frames
  for (let i = 0; i < frameCount; i++) {
    frames.push({
      points: points[i]!,
      timestampSec: timestamps[i]!,
      mask: masks[i]!,
    });
  }

  return { header, frames };
}
