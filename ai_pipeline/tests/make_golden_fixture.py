"""Dựng fixture cho Golden Contract Test T-02.

Chạy lại mỗi khi thay file .onnx:

    py -3 -m ai_pipeline.tests.make_golden_fixture

Fixture ghi lại logits do PyTorch sinh ra trên 20 mẫu chuẩn. Hai phía sau đó
đối chiếu với nó:
  - `test_golden_contract_t02.py`  — onnxruntime (Python)
  - `frontend/tests/goldenContract.test.ts` — onnxruntime-web (JavaScript)

Fixture KHÔNG chứa tensor đầu vào (xem golden_samples.py để biết vì sao), chỉ
chứa checksum của chúng. Nhờ vậy khi test đỏ ta phân biệt được ngay hai nguyên
nhân rất khác nhau: bộ sinh mẫu hai bên đã lệch nhau, hay hai runtime cho ra
kết quả khác nhau.
"""

from __future__ import annotations

import json
import pathlib

import numpy as np
import onnx
import torch

from ai_pipeline.models.vsl_classifier_v2 import VSLClassifierV2
from ai_pipeline.tests.golden_samples import SO_MAU, dung_mau

GOC = pathlib.Path(__file__).resolve().parents[2]
DUONG_ONNX = GOC / "frontend" / "public" / "models" / "vsl_model.onnx"
DUONG_FIXTURE = GOC / "ai_pipeline" / "tests" / "fixtures" / "golden_v2.json"


def bam_fnv1a(mang: np.ndarray) -> int:
    """FNV-1a 32 bit trên byte float32 little-endian.

    Dùng số nguyên chứ không dùng tổng dấu phẩy động: tổng float phụ thuộc thứ
    tự cộng và có thể trùng nhau dù dữ liệu khác, còn hash thì không.
    """
    byte = np.ascontiguousarray(mang, dtype="<f4").tobytes()
    h = 0x811C9DC5
    for b in byte:
        h ^= b
        h = (h * 0x01000193) % 2**32
    return h


def main() -> None:
    mo_hinh_onnx = onnx.load(str(DUONG_ONNX))
    meta = {p.key: p.value for p in mo_hinh_onnx.metadata_props}
    weight_seed = int(meta["weight_seed"])

    model = VSLClassifierV2(seed=weight_seed)
    model.eval()

    mau_list = []
    with torch.no_grad():
        for i in range(SO_MAU):
            m = dung_mau(i)
            logits = model(
                torch.from_numpy(m["landmarks"]),
                torch.from_numpy(m["mask"]),
                torch.from_numpy(m["timestamps"]),
            )
            mau_list.append(
                {
                    "chi_so": i,
                    "bam_landmarks": bam_fnv1a(m["landmarks"]),
                    "bam_mask": bam_fnv1a(m["mask"]),
                    "bam_timestamps": bam_fnv1a(m["timestamps"]),
                    "logits": [float(x) for x in logits.numpy().ravel()],
                }
            )

    fixture = {
        "_ghi_chu": (
            "Sinh bởi ai_pipeline/tests/make_golden_fixture.py. Đừng sửa tay. "
            "Chạy lại script mỗi khi thay file .onnx."
        ),
        "weight_seed": weight_seed,
        "interface_version": meta.get("interface_version"),
        "model_kind": meta.get("model_kind"),
        "so_mau": SO_MAU,
        "nguong_sai_lech": 1e-3,
        "mau": mau_list,
    }

    DUONG_FIXTURE.parent.mkdir(parents=True, exist_ok=True)
    DUONG_FIXTURE.write_text(json.dumps(fixture, indent=2), encoding="utf-8")
    kb = DUONG_FIXTURE.stat().st_size / 1024
    print(f"OK: {DUONG_FIXTURE.relative_to(GOC)} ({kb:.0f} KB, {SO_MAU} mau)")


if __name__ == "__main__":
    main()
