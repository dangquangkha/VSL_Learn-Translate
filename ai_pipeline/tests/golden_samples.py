"""Bộ sinh 20 mẫu chuẩn cho Golden Contract Test T-02.

Cùng thuật toán này được cài lại y hệt ở `frontend/tests/goldenSamples.ts`.
Hai bên PHẢI sinh ra byte float32 giống hệt nhau, nếu không phép so sánh
PyTorch ↔ onnxruntime-web trở nên vô nghĩa.

Vì sao không lưu thẳng tensor vào fixture: 20 mẫu × (60×75×4 + 60×3 + 60) số
float32 là ~1,5 MB nhị phân, ~2 MB nếu mã hoá base64. Sinh lại tất định ở cả
hai phía giữ fixture còn ~30 KB mà vẫn bảo đảm hai bên nạp đúng cùng đầu vào.

Vì sao tự viết LCG thay vì dùng torch.randn hay Math.random: không bộ sinh
ngẫu nhiên có sẵn nào của Python và JavaScript cho ra cùng một dãy số. LCG
dưới đây chỉ dùng số học số nguyên 32 bit nên tái lập được ở mọi ngôn ngữ.
"""

from __future__ import annotations

import numpy as np

# Hợp đồng ONNX — xem ai_pipeline/models/vsl_classifier_v2.py
NUM_FRAMES_IN = 60
NUM_POINTS_RAW = 75
VALUES_PER_POINT = 4
NUM_MASK_CH = 3

SO_MAU = 20
SEED_GOC = 20260824

# Hằng số LCG kinh điển (Numerical Recipes). Chu kỳ 2^32.
_LCG_A = 1664525
_LCG_C = 1013904223
_LCG_M = 2**32


class BoSinh:
    """LCG 32 bit. Mỗi lần gọi trả một float trong [-1, 1)."""

    def __init__(self, seed: int) -> None:
        self.trang_thai = seed % _LCG_M

    def ke_tiep(self) -> float:
        self.trang_thai = (_LCG_A * self.trang_thai + _LCG_C) % _LCG_M
        # Chia trong float64 rồi mới ép về float32 ở nơi gọi — JS làm y hệt.
        return (self.trang_thai / _LCG_M) * 2.0 - 1.0


def dung_mau(chi_so: int) -> dict[str, np.ndarray]:
    """Dựng mẫu thứ `chi_so` (0-based). Tất định theo SEED_GOC + chi_so."""
    g = BoSinh(SEED_GOC + chi_so)

    landmarks = np.empty(NUM_FRAMES_IN * NUM_POINTS_RAW * VALUES_PER_POINT, dtype=np.float32)
    for i in range(landmarks.size):
        landmarks[i] = np.float32(g.ke_tiep())

    # Mask 0/1: ~90% khung thấy đủ ba nhóm điểm, phần còn lại khuyết — giống
    # dữ liệu thật, nơi tay hay ra khỏi khung.
    mask = np.empty(NUM_FRAMES_IN * NUM_MASK_CH, dtype=np.float32)
    for i in range(mask.size):
        mask[i] = np.float32(1.0 if g.ke_tiep() < 0.8 else 0.0)

    # Timestamps tăng dần ~1/30 giây mỗi khung, có dao động nhỏ như webcam thật.
    timestamps = np.empty(NUM_FRAMES_IN, dtype=np.float32)
    t = 0.0
    for i in range(NUM_FRAMES_IN):
        timestamps[i] = np.float32(t)
        t += 1.0 / 30.0 + g.ke_tiep() * 0.002

    return {
        "landmarks": landmarks.reshape(1, NUM_FRAMES_IN, NUM_POINTS_RAW, VALUES_PER_POINT),
        "mask": mask.reshape(1, NUM_FRAMES_IN, NUM_MASK_CH),
        "timestamps": timestamps.reshape(1, NUM_FRAMES_IN),
    }
