import apiClient from './apiClient'

// EARS[FR-008-23, FR-008-24] — nguồn model cho chế độ Học.
//
// P4-6: KHÔNG hằng số cứng đường dẫn ONNX. Khi mốc m3 xong, chỉ cần kích hoạt
// bản model mới trong registry là chế độ Học dùng ngay, không phải sửa mã.

export interface ActiveModel {
  /** URL tải file .onnx. */
  modelUrl: string
  /** SHA256 của danh sách nhãn, để đối chiếu với labels.ts. */
  labelHash?: string
  version?: string
}

/**
 * Ném lỗi khi chưa có bản model nào được kích hoạt hoặc registry lỗi.
 *
 * Người gọi PHẢI hiển thị "Chưa có model khả dụng" và vô hiệu hoá nút luyện —
 * KHÔNG được im lặng rơi về một đường dẫn cứng, vì như vậy người học sẽ nhận
 * điểm từ một model không ai biết là bản nào (FR-008-24).
 */
export async function getActiveModelUrl(): Promise<string> {
  const { data } = await apiClient.get<ActiveModel>('/api/model/active')
  if (!data?.modelUrl) {
    throw new Error('Chưa có model khả dụng')
  }
  return data.modelUrl
}
