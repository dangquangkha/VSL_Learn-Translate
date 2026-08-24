"""Golden Contract Test T-02 — interface ONNX 3 tensor.

Hiến chương (`.specify/memory/constitution.md` §102–103) và `AGENTS.md` đều
chốt: sai lệch logits giữa PyTorch và `onnxruntime-web` trên 20 mẫu chuẩn phải
< 1e-3, vượt ngưỡng là chặn phát hành.

Phép đo đó bắc qua hai chặng, mỗi chặng một test:

  PyTorch  ──chặng 1 (file này)──▶  onnxruntime (Python)
  PyTorch  ──chặng 2──▶  onnxruntime-web  (frontend/tests/goldenContract.test.ts)

Cả hai chặng đều đối chiếu với cùng một fixture chứa logits do PyTorch sinh ra,
nên chúng đo đúng thứ hiến chương yêu cầu chứ không đo lẫn nhau.

Bản trước của file này nhắm interface CŨ một tensor `[B, T, 333]` và đã bị
`@pytest.mark.skip` từ khi interface đó bị loại bỏ ở `specs/010-p1-foundation`
§2.1. Nay viết lại cho interface 3 tensor và đã bỏ skip.

LƯU Ý: model hiện tại là model GIẢ (`model_kind = dummy`, trọng số sinh từ
seed). Test này kiểm HỢP ĐỒNG SỐ HỌC giữa hai runtime, không kiểm độ chính xác
nhận dạng — cái đó phải chờ model thật ở P1-9. Khi thay file .onnx, chạy lại
`py -3 -m ai_pipeline.tests.make_golden_fixture` rồi chạy lại test này.
"""

from __future__ import annotations

import json
import pathlib

import numpy as np
import onnxruntime as ort
import pytest

from ai_pipeline.tests.golden_samples import dung_mau
from ai_pipeline.tests.make_golden_fixture import bam_fnv1a

GOC = pathlib.Path(__file__).resolve().parents[2]
DUONG_ONNX = GOC / "frontend" / "public" / "models" / "vsl_model.onnx"
DUONG_FIXTURE = GOC / "ai_pipeline" / "tests" / "fixtures" / "golden_v2.json"

NGUONG = 1e-3


@pytest.fixture(scope="module")
def fixture_vang() -> dict:
    if not DUONG_FIXTURE.exists():
        pytest.fail(
            f"Thieu {DUONG_FIXTURE}. Chay: py -3 -m ai_pipeline.tests.make_golden_fixture"
        )
    return json.loads(DUONG_FIXTURE.read_text(encoding="utf-8"))


@pytest.fixture(scope="module")
def phien_onnx() -> ort.InferenceSession:
    if not DUONG_ONNX.exists():
        pytest.fail(f"Thieu {DUONG_ONNX}")
    return ort.InferenceSession(str(DUONG_ONNX))


# EARS[T-02, P1-10] — chặng 1: PyTorch ↔ onnxruntime (Python)
def test_logits_khop_giua_pytorch_va_onnxruntime(fixture_vang, phien_onnx):
    sai_lech_lon_nhat = 0.0
    mau_te_nhat = -1

    for ban_ghi in fixture_vang["mau"]:
        i = ban_ghi["chi_so"]
        m = dung_mau(i)

        # Chốt trước: đầu vào đúng là đầu vào đã dùng khi dựng fixture. Không có
        # bước này thì một thay đổi trong bộ sinh mẫu sẽ hiện ra dưới dạng
        # "hai runtime lệch nhau", dẫn người đọc đi sai hướng hoàn toàn.
        assert bam_fnv1a(m["landmarks"]) == ban_ghi["bam_landmarks"], (
            f"Mau {i}: bo sinh mau da doi so voi luc dung fixture. "
            "Chay lai make_golden_fixture.py."
        )

        ra = phien_onnx.run(
            ["logits"],
            {
                "landmarks": m["landmarks"],
                "mask": m["mask"],
                "timestamps": m["timestamps"],
            },
        )[0].ravel()

        mong_doi = np.asarray(ban_ghi["logits"], dtype=np.float64)
        lech = float(np.max(np.abs(ra.astype(np.float64) - mong_doi)))
        if lech > sai_lech_lon_nhat:
            sai_lech_lon_nhat = lech
            mau_te_nhat = i

    assert sai_lech_lon_nhat < NGUONG, (
        f"Sai lech logits {sai_lech_lon_nhat:.3e} >= nguong {NGUONG:.0e} "
        f"(te nhat o mau {mau_te_nhat}). Day la dieu kien chan phat hanh."
    )


def test_fixture_khop_voi_file_onnx_dang_dung(fixture_vang):
    """Fixture cũ đi với model mới là bẫy im lặng — chặn ngay từ đầu."""
    import onnx

    meta = {p.key: p.value for p in onnx.load(str(DUONG_ONNX)).metadata_props}
    assert int(meta["weight_seed"]) == fixture_vang["weight_seed"], (
        "weight_seed cua file .onnx khac fixture. Chay lai: "
        "py -3 -m ai_pipeline.tests.make_golden_fixture"
    )
    assert meta.get("interface_version") == fixture_vang["interface_version"]
